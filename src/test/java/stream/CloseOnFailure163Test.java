package stream;

import java.io.*;
import java.lang.management.ManagementFactory;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;

import javax.management.AttributeNotFoundException;
import javax.management.ObjectName;
import javax.xml.stream.XMLStreamException;
import javax.xml.transform.stream.StreamSource;

import org.codehaus.stax2.XMLInputFactory2;
import org.codehaus.stax2.io.Stax2FileSource;
import org.codehaus.stax2.io.Stax2Source;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.fasterxml.aalto.stax.InputFactoryImpl;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

// [aalto-xml#163] Input opened by the factory must be closed if reader creation
// fails; input passed by the caller must not.
public class CloseOnFailure163Test extends base.BaseTestCase
{
    // First fails for byte input only, second for both byte and character input
    private final static String BAD_ENCODING = "<?xml version='1.0' encoding='UTF-16'?><root/>";
    private final static String BAD_VERSION = "<?xml version='3.0'?><root/>";

    private final XMLInputFactory2 F = new InputFactoryImpl();

    @TempDir
    Path _tempDir;

    @Test
    public void testUrl() throws Exception
    {
        for (String doc : new String[] { BAD_ENCODING, BAD_VERSION }) {
            TrackedStream in = new TrackedStream(doc);
            _verifyFails(() -> F.createXMLStreamReader(_url(in)));
            assertEquals(1, in.closed);

            TrackedStream in2 = new TrackedStream(doc);
            _verifyFails(() -> F.createXMLEventReader(_url(in2)));
            assertEquals(1, in2.closed);
        }
    }

    @Test
    public void testStax2SourceWithStream() throws Exception
    {
        for (String doc : new String[] { BAD_ENCODING, BAD_VERSION }) {
            TrackedStream in = new TrackedStream(doc);
            _verifyFails(() -> F.createXMLStreamReader(new TestSource(in, null)));
            assertEquals(1, in.closed);
        }
    }

    @Test
    public void testStax2SourceWithReader() throws Exception
    {
        TrackedReader r = new TrackedReader(BAD_VERSION);
        _verifyFails(() -> F.createXMLStreamReader(new TestSource(null, r)));
        assertEquals(1, r.closed);
    }

    // Failure to close must not hide the original problem
    @Test
    public void testFailingClose() throws Exception
    {
        TrackedStream in = new TrackedStream(BAD_ENCODING) {
            @Override
            public void close() throws IOException {
                super.close();
                throw new IOException("close failed");
            }
        };
        XMLStreamException e = _verifyFails(() -> F.createXMLStreamReader(_url(in)));
        verifyException(e, "Declared encoding 'UTF-16'");
        assertEquals(1, in.closed);
        assertEquals(1, e.getSuppressed().length);
        assertEquals("close failed", e.getSuppressed()[0].getMessage());
    }

    @Test
    public void testCallerInputLeftOpen() throws Exception
    {
        TrackedStream in = new TrackedStream(BAD_VERSION);
        _verifyFails(() -> F.createXMLStreamReader(in));
        TrackedStream in2 = new TrackedStream(BAD_VERSION);
        _verifyFails(() -> F.createXMLStreamReader(new StreamSource(in2, "test.xml")));
        assertEquals(0, in.closed + in2.closed);

        TrackedReader r = new TrackedReader(BAD_VERSION);
        _verifyFails(() -> F.createXMLStreamReader(r));
        TrackedReader r2 = new TrackedReader(BAD_VERSION);
        _verifyFails(() -> F.createXMLStreamReader(new StreamSource(r2, "test.xml")));
        assertEquals(0, r.closed + r2.closed);
    }

    // Streams for files can not be intercepted, so count file descriptors
    @Test
    public void testFiles() throws Exception
    {
        File f = _tempDir.resolve("bad.xml").toFile();
        Files.write(f.toPath(), BAD_ENCODING.getBytes(StandardCharsets.UTF_8));

        _verifyNoFileLeak(() -> F.createXMLStreamReader(f));
        _verifyNoFileLeak(() -> F.createXMLStreamReader(f.toURI().toURL()));
        _verifyNoFileLeak(() -> F.createXMLStreamReader(new StreamSource(f.getAbsolutePath())));
        _verifyNoFileLeak(() -> F.createXMLStreamReader(new Stax2FileSource(f)));
    }

    private void _verifyNoFileLeak(Callable<?> call) throws Exception
    {
        _verifyFails(call); // so that classes are loaded before counting
        final int count = 200;
        long before = _openFileCount();
        for (int i = 0; i < count; ++i) {
            _verifyFails(call);
        }
        // Leave room for unrelated files opened by JVM
        long leaked = _openFileCount() - before;
        assertTrue(leaked < count / 2, "Leaked "+leaked+" file descriptors");
    }

    private static long _openFileCount() throws Exception
    {
        try {
            return ((Number) ManagementFactory.getPlatformMBeanServer().getAttribute(
                    new ObjectName(ManagementFactory.OPERATING_SYSTEM_MXBEAN_NAME),
                    "OpenFileDescriptorCount")).longValue();
        } catch (AttributeNotFoundException e) { // only available on Unix
            assumeTrue(false, "Can not count open files on this platform");
            return 0L;
        }
    }

    private static XMLStreamException _verifyFails(Callable<?> call) {
        return assertThrows(XMLStreamException.class, call::call);
    }

    private static URL _url(final InputStream in) throws IOException
    {
        return new URL(null, "test://host/doc.xml", new URLStreamHandler() {
            @Override
            protected URLConnection openConnection(URL u) {
                return new URLConnection(u) {
                    @Override
                    public void connect() { }

                    @Override
                    public InputStream getInputStream() { return in; }
                };
            }
        });
    }

    static class TrackedStream extends ByteArrayInputStream
    {
        int closed;

        TrackedStream(String doc) { super(doc.getBytes(StandardCharsets.UTF_8)); }

        @Override
        public void close() throws IOException { ++closed; }
    }

    static class TrackedReader extends StringReader
    {
        int closed;

        TrackedReader(String doc) { super(doc); }

        @Override
        public void close() {
            ++closed;
            super.close();
        }
    }

    static class TestSource extends Stax2Source
    {
        private final InputStream _in;
        private final Reader _reader;

        TestSource(InputStream in, Reader r) {
            _in = in;
            _reader = r;
        }

        @Override
        public URL getReference() { return null; }

        @Override
        public InputStream constructInputStream() { return _in; }

        @Override
        public Reader constructReader() { return _reader; }
    }
}

package async;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;

import com.fasterxml.aalto.AsyncByteArrayFeeder;
import com.fasterxml.aalto.AsyncByteBufferFeeder;
import com.fasterxml.aalto.AsyncXMLInputFactory;
import com.fasterxml.aalto.AsyncXMLStreamReader;

import org.junit.jupiter.api.Test;

import static com.fasterxml.aalto.AsyncXMLStreamReader.EVENT_INCOMPLETE;

import static org.junit.jupiter.api.Assertions.*;

// for [aalto-xml#147]: truncated documents must be reported after `endOfInput()`
public class AsyncEndOfInput147Test extends AsyncTestBase
{
    private final static int[] CHUNK_SIZES = { 1, 2, 3, 7, 1000 };

    private final static String IN_PROLOG = "Unexpected End-of-input in prolog";
    private final static String IN_TREE = "Unexpected End-of-input in xml document";
    private final static String IN_EPILOG = "Unexpected End-of-input in epilog";

    @Test
    public void testTruncatedInProlog() throws Exception
    {
        for (String xml : new String[] { "", " ", "\r", "<?xml", "<?xml version='1.0'",
                "<?xml version='1.0'?>", " <", "<!", "<!-", "<!-- x", "<?pi", "<?pi x?",
                "<!DOCTYPE", "<!DOCTYPE r SYSTEM 's' [", "<!DOCTYPE r SYSTEM 's' [ <!-- ", "<r", "<r a='1" }) {
            _verifyFails(xml, IN_PROLOG);
        }
    }

    @Test
    public void testTruncatedInTree() throws Exception
    {
        for (String xml : new String[] { "<r>", "<r>text", "<r>text\r", "<r>x]]", "<r>\u00E9",
                "<r>&", "<r>&am", "<r>a&#x4", "<r><", "<r><b", "<r><b/>", "<r></", "<r></r",
                "<r><!", "<r><!-- x-", "<r><![CDA", "<r><![CDATA[x]]", "<r><?pi x" }) {
            _verifyFails(xml, IN_TREE);
        }
    }

    @Test
    public void testTruncatedInEpilog() throws Exception
    {
        for (String xml : new String[] { "<r/><", "<r/> <!", "<r/><!-", "<r/><!--", "<r/><!-- x --",
                "<r/><?", "<r/><?pi", "<r/><?pi x?" }) {
            _verifyFails(xml, IN_EPILOG);
        }
    }

    @Test
    public void testCompleteDocuments() throws Exception
    {
        for (String xml : new String[] { "<r/>", "<r></r>", "<r/> ", "<r/>\n", "<r/>\r", "<r/>\r\n",
                "<r/> \r", "<r/><!-- x -->", "<r/><?pi x?>\r" }) {
            _parseAll(xml.getBytes(StandardCharsets.UTF_8));
        }
    }

    // Input cut after every byte, up to end of root element
    @Test
    public void testTruncatedAnywhere() throws Exception
    {
        final byte[] doc = ("\uFEFF<?xml version='1.0' encoding='UTF-8' standalone='yes'?>\r\n<?pi data?><!-- c -->"
                +"<!DOCTYPE root PUBLIC 'pub' 'sys' [ <!-- ' --> <?x '?> <!ELEMENT root ANY> ]>\r"
                +"<root xmlns='urn:a' xmlns:b='urn:b' b:attr='a&amp;&#65;\u00E9'>text \u4567\r\n]] &lt;&#x41;&amp;"
                +"<b:x/><![CDATA[ ]] ]]><!-- - --><?pi ? ?></root>").getBytes(StandardCharsets.UTF_8);
        _parseAll(doc);
        for (int len = 0; len < doc.length; ++len) {
            final byte[] part = Arrays.copyOf(doc, len);
            assertThrows(XMLStreamException.class, () -> _parse(part, 1, false, false, false), "length "+len);
            _verifyFails(part, null);
        }
    }

    private void _verifyFails(String xml, String msg) throws Exception {
        _verifyFails(xml.getBytes(StandardCharsets.UTF_8), msg);
    }

    private void _verifyFails(byte[] xml, String msg) throws Exception
    {
        _forAll((chunk, buffer, coalesce, eager) -> {
            XMLStreamException e = assertThrows(XMLStreamException.class,
                    () -> _parse(xml, chunk, buffer, coalesce, eager),
                    () -> "Document: "+new String(xml, StandardCharsets.UTF_8));
            if (msg != null) {
                verifyException(e, msg);
            }
        });
    }

    private void _parseAll(byte[] xml) throws Exception {
        _forAll((chunk, buffer, coalesce, eager) -> _parse(xml, chunk, buffer, coalesce, eager));
    }

    private interface Check {
        void run(int chunkSize, boolean useBuffer, boolean coalesce, boolean eagerEnd) throws Exception;
    }

    private void _forAll(Check check) throws Exception
    {
        final boolean[] both = { false, true };
        for (int chunkSize : CHUNK_SIZES) {
            for (boolean useBuffer : both) {
                for (boolean coalesce : both) {
                    for (boolean eagerEnd : both) {
                        check.run(chunkSize, useBuffer, coalesce, eagerEnd);
                    }
                }
            }
        }
    }

    // Parses until END_DOCUMENT; verifies that EVENT_INCOMPLETE is not returned after end of input.
    // If `eagerEnd`, end of input is indicated along with the last chunk; otherwise only once
    // all of it has been consumed
    private void _parse(byte[] xml, int chunkSize, boolean useBuffer, boolean coalesce,
            boolean eagerEnd) throws XMLStreamException
    {
        final AsyncXMLInputFactory f = newAsyncInputFactory();
        f.setProperty(XMLInputFactory.IS_COALESCING, coalesce);
        final AsyncXMLStreamReader<?> sr = useBuffer
                ? f.createAsyncForByteBuffer() : f.createAsyncForByteArray();
        int offset = 0;
        boolean ended = false;
        int type;

        while ((type = sr.next()) != END_DOCUMENT) {
            if (type != EVENT_INCOMPLETE) {
                continue;
            }
            assertFalse(ended, "EVENT_INCOMPLETE after endOfInput()");
            assertTrue(sr.getInputFeeder().needMoreInput());
            final int len = Math.min(chunkSize, xml.length - offset);
            if (len > 0) {
                if (useBuffer) {
                    ((AsyncByteBufferFeeder) sr.getInputFeeder()).feedInput(ByteBuffer.wrap(xml, offset, len));
                } else {
                    ((AsyncByteArrayFeeder) sr.getInputFeeder()).feedInput(xml, offset, len);
                }
                offset += len;
            }
            if (len == 0 || (eagerEnd && offset == xml.length)) {
                sr.getInputFeeder().endOfInput();
                ended = true;
            }
        }
        sr.close();
    }
}

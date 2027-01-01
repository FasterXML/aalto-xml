package async;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.Set;
import java.util.concurrent.FutureTask;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;

import org.codehaus.stax2.XMLInputFactory2;
import org.codehaus.stax2.XMLStreamReader2;

import com.fasterxml.aalto.AsyncByteArrayFeeder;
import com.fasterxml.aalto.AsyncByteBufferFeeder;
import com.fasterxml.aalto.AsyncXMLInputFactory;
import com.fasterxml.aalto.AsyncXMLStreamReader;
import com.fasterxml.aalto.UncheckedStreamException;

import static com.fasterxml.aalto.AsyncXMLStreamReader.EVENT_INCOMPLETE;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Base class for tests that parse the same document using all combinations of input chunk
 * size, feeder type and parsing mode, and expect the same outcome from all of them.
 *<p>
 * Events are compared using a simple String notation:
 *<ul>
 * <li>Start element: {@code <{uri}prefix:name {uri}prefix:attr="value" xmlns:prefix="uri">}
 * <li>End element: {@code </name>}
 * <li>Text: {@code T[text]} (adjacent segments combined), CDATA: {@code C[text]}
 * <li>Comment: {@code #[text]}, PI: {@code ?[target|data]}, DTD: {@code D[root|publicId|systemId|subset]}
 * <li>Unexpanded entity: {@code &[name]}
 *</ul>
 * When skipping, textual content is not accessed, and is left out of the notation
 */
public abstract class AsyncChunkedTestBase extends AsyncTestBase
{
    private final static int[] CHUNK_SIZES = { 1, 2, 3, 4, 5, 6, 7, 11, 64, Integer.MAX_VALUE };

    protected final static String[] LINEFEEDS = { "\n", "\r", "\r\n" };

    // Length from which content is expected to not fit in initial buffers
    private final static int LONG_DOCUMENT = 1000;

    protected enum Mode {
        READ, READ_COALESCING, READ_EAGER, SKIP, SKIP_COALESCING;

        boolean skips() { return this == SKIP || this == SKIP_COALESCING; }
        boolean coalesces() { return this == READ_COALESCING || this == SKIP_COALESCING; }
    }

    protected interface TokenSource {
        int next() throws XMLStreamException;
    }

    protected interface Check {
        void run(int chunkSize, boolean useBuffer, Mode mode) throws Exception;
    }

    /**
     * Helper for reading events, feeding input in chunks of given size as necessary
     */
    protected static class ChunkedInput
    {
        private final AsyncXMLStreamReader<?> _reader;
        private final byte[] _xml;
        private final int _chunkSize;
        private int _offset;

        public ChunkedInput(AsyncXMLStreamReader<?> sr, byte[] xml, int chunkSize) {
            _reader = sr;
            _xml = xml;
            _chunkSize = chunkSize;
        }

        // Never returns EVENT_INCOMPLETE
        public int nextToken() throws XMLStreamException
        {
            int type;
            while ((type = _reader.next()) == EVENT_INCOMPLETE) {
                assertTrue(_reader.getInputFeeder().needMoreInput(), "Got EVENT_INCOMPLETE, can not feed more input");
                final int len = Math.min(_chunkSize, _xml.length - _offset);
                if (len == 0) {
                    _reader.getInputFeeder().endOfInput();
                } else {
                    feedChunk(_xml, _offset, len);
                    _offset += len;
                }
            }
            return type;
        }

        protected void feedChunk(byte[] xml, int offset, int len) throws XMLStreamException {
            feed(_reader, xml, offset, len);
        }
    }

    protected final static Set<Mode> ALL_MODES = EnumSet.allOf(Mode.class);
    protected final static Set<Mode> READING = EnumSet.of(Mode.READ, Mode.READ_COALESCING, Mode.READ_EAGER);

    protected void forAll(Set<Mode> modes, Check check) throws Exception
    {
        for (int chunkSize : CHUNK_SIZES) {
            for (Mode mode : modes) {
                check.run(chunkSize, false, mode);
                check.run(chunkSize, true, mode);
            }
        }
    }

    protected void verifyEvents(String xml, String expRead, String expSkip) throws Exception {
        verifyEvents(ALL_MODES, utf8(xml), expRead, expSkip);
    }

    protected void verifyEvents(Set<Mode> modes, byte[] xml, String expRead, String expSkip) throws Exception
    {
        forAll(modes, (chunkSize, useBuffer, mode) -> {
            String actual;
            try {
                actual = (xml.length < LONG_DOCUMENT) ? parse(xml, chunkSize, useBuffer, mode)
                        : parseWithNewBuffers(xml, chunkSize, useBuffer, mode);
            } catch (Exception e) {
                throw new AssertionError("Failed to parse, "+desc(xml, chunkSize, useBuffer, mode)+": "+e, e);
            }
            assertEquals(mode.skips() ? expSkip : expRead, actual, () -> desc(xml, chunkSize, useBuffer, mode));
        });
    }

    protected void verifyFails(String xml, String expMsg) throws Exception {
        verifyFails(ALL_MODES, utf8(xml), expMsg);
    }

    protected void verifyFails(byte[] xml, String expMsg) throws Exception {
        verifyFails(ALL_MODES, xml, expMsg);
    }

    protected void verifyFails(Set<Mode> modes, String xml, String expMsg) throws Exception {
        verifyFails(modes, utf8(xml), expMsg);
    }

    protected void verifyFails(Set<Mode> modes, byte[] xml, String expMsg) throws Exception
    {
        forAll(modes, (chunkSize, useBuffer, mode) -> {
            XMLStreamException e = assertThrows(XMLStreamException.class, () -> {
                try {
                    parse(xml, chunkSize, useBuffer, mode);
                } catch (UncheckedStreamException e2) { // from "getText()", if lazily parsed
                    throw e2.getCause();
                }
            }, () -> desc(xml, chunkSize, useBuffer, mode));
            assertTrue(String.valueOf(e.getMessage()).contains(expMsg),
                    () -> "Expected message with '"+expMsg+"', got '"+e.getMessage()+"'; "
                            +desc(xml, chunkSize, useBuffer, mode));
        });
    }

    /**
     * Verifies line number at the end of document, using all kinds of linefeeds
     *
     * @param template Document with '%' in place of linefeeds
     */
    protected void verifyLineCounts(String template) throws Exception
    {
        for (String linefeed : LINEFEEDS) {
            verifyLineCount(template, linefeed);
        }
    }

    private void verifyLineCount(String template, String linefeed) throws Exception
    {
        final int expLine = template.split("%", -1).length;
        final byte[] xml = utf8(template.replace("%", linefeed));

        forAll(ALL_MODES, (chunkSize, useBuffer, mode) -> {
            final AsyncXMLStreamReader<?> sr = createReader(useBuffer, mode);
            final ChunkedInput input = new ChunkedInput(sr, xml, chunkSize);
            while (input.nextToken() != END_DOCUMENT) { }
            assertEquals(expLine, sr.getLocationInfo().getCurrentLocation().getLineNumber(),
                    () -> desc(xml, chunkSize, useBuffer, mode));
        });
    }

    protected static byte[] utf8(String str) {
        return str.getBytes(StandardCharsets.UTF_8);
    }

    protected AsyncXMLStreamReader<?> createReader(boolean useBuffer, Mode mode) throws XMLStreamException
    {
        final AsyncXMLInputFactory f = newAsyncInputFactory();
        f.setProperty(XMLInputFactory.IS_COALESCING, mode.coalesces());
        f.setProperty(XMLInputFactory2.P_LAZY_PARSING, mode != Mode.READ_EAGER);
        return useBuffer ? f.createAsyncForByteBuffer() : f.createAsyncForByteArray();
    }

    protected static void feed(AsyncXMLStreamReader<?> sr, byte[] data, int offset, int len)
        throws XMLStreamException
    {
        if (sr.getInputFeeder() instanceof AsyncByteBufferFeeder) {
            ((AsyncByteBufferFeeder) sr.getInputFeeder()).feedInput(ByteBuffer.wrap(data, offset, len));
        } else {
            ((AsyncByteArrayFeeder) sr.getInputFeeder()).feedInput(data, offset, len);
        }
    }

    // Buffers are recycled using a `ThreadLocal`, and retain their size: so to have
    // buffers fill up need to use a new thread
    private String parseWithNewBuffers(byte[] xml, int chunkSize, boolean useBuffer, Mode mode) throws Exception
    {
        final FutureTask<String> task = new FutureTask<>(() -> parse(xml, chunkSize, useBuffer, mode));
        new Thread(task).start();
        return task.get();
    }

    private String parse(byte[] xml, int chunkSize, boolean useBuffer, Mode mode) throws XMLStreamException
    {
        final AsyncXMLStreamReader<?> sr = createReader(useBuffer, mode);
        final ChunkedInput input = new ChunkedInput(sr, xml, chunkSize);
        final String events = readEvents(sr, input::nextToken, mode.skips());
        sr.close();
        return events;
    }

    /**
     * Reads all events, returned using notation explained in class description. Can be used
     * for blocking readers as well.
     */
    protected String readEvents(XMLStreamReader2 sr, TokenSource tokens, boolean skip) throws XMLStreamException
    {
        final StringBuilder sb = new StringBuilder();
        int openText = 0; // type of the text event for which closing bracket is yet to be added
        int type;

        while ((type = tokens.next()) != END_DOCUMENT) {
            if (type != openText) {
                if (openText != 0) {
                    sb.append(']');
                    openText = 0;
                }
                if (type == CHARACTERS || type == CDATA) {
                    sb.append(type == CDATA ? "C[" : "T[");
                    openText = type;
                }
            }
            appendEvent(sb, sr, type, skip);
        }
        return sb.toString();
    }

    private void appendEvent(StringBuilder sb, XMLStreamReader2 sr, int type, boolean skip)
        throws XMLStreamException
    {
        switch (type) {
        case START_DOCUMENT:
            break;
        case START_ELEMENT:
            sb.append('<');
            appendName(sb, sr.getNamespaceURI(), sr.getPrefix(), sr.getLocalName());
            for (int i = 0; i < sr.getAttributeCount(); ++i) {
                sb.append(' ');
                appendName(sb, sr.getAttributeNamespace(i), sr.getAttributePrefix(i), sr.getAttributeLocalName(i));
                sb.append("=\"").append(sr.getAttributeValue(i)).append('"');
            }
            for (int i = 0; i < sr.getNamespaceCount(); ++i) {
                final String prefix = sr.getNamespacePrefix(i);
                final String uri = sr.getNamespaceURI(i);
                sb.append(" xmlns").append(isEmpty(prefix) ? "" : ":"+prefix)
                    .append("=\"").append(uri == null ? "" : uri).append('"');
            }
            sb.append('>');
            break;
        case END_ELEMENT:
            sb.append("</").append(sr.getLocalName()).append('>');
            break;
        case CHARACTERS:
        case CDATA:
            if (!skip) {
                sb.append(sr.getText());
            }
            break;
        case COMMENT:
            sb.append("#[").append(skip ? "" : sr.getText()).append(']');
            break;
        case PROCESSING_INSTRUCTION:
            sb.append("?[").append(sr.getPITarget());
            if (!skip) {
                sb.append('|').append(sr.getPIData());
            }
            sb.append(']');
            break;
        case DTD:
            sb.append("D[").append(sr.getPrefixedName());
            if (!skip) {
                sb.append('|').append(sr.getDTDInfo().getDTDPublicId())
                    .append('|').append(sr.getDTDInfo().getDTDSystemId())
                    .append('|').append(sr.getText());
            }
            sb.append(']');
            break;
        case ENTITY_REFERENCE:
            sb.append("&[").append(sr.getLocalName()).append(']');
            // never expanded; must not expose text of the preceding event either
            assertEquals("", sr.getText(), "Text of unexpanded entity");
            break;
        default:
            fail("Unexpected event: "+tokenTypeDesc(type));
        }
    }

    private static void appendName(StringBuilder sb, String uri, String prefix, String localName)
    {
        if (!isEmpty(uri)) {
            sb.append('{').append(uri).append('}');
        }
        if (!isEmpty(prefix)) {
            sb.append(prefix).append(':');
        }
        sb.append(localName);
    }

    private static boolean isEmpty(String str) {
        return str == null || str.isEmpty();
    }

    protected static String desc(byte[] xml, int chunkSize, boolean useBuffer, Mode mode)
    {
        String doc = new String(xml, StandardCharsets.UTF_8);
        if (doc.length() > 200) {
            doc = doc.substring(0, 200)+"...";
        }
        return "chunk size: "+chunkSize+", "+(useBuffer ? "ByteBuffer" : "byte[]")+", mode: "+mode
                +", document: "+doc;
    }
}

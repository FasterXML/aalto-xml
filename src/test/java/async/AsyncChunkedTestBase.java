package async;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.Set;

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

    protected enum Mode {
        READ, READ_COALESCING, READ_EAGER, SKIP, SKIP_COALESCING;

        boolean skips() { return this == SKIP || this == SKIP_COALESCING; }
        boolean coalesces() { return this == READ_COALESCING || this == SKIP_COALESCING; }
    }

    protected interface Check {
        void run(int chunkSize, boolean useBuffer, Mode mode) throws Exception;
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
            final String desc = desc(xml, chunkSize, useBuffer, mode);
            String actual;
            try {
                actual = parse(xml, chunkSize, useBuffer, mode);
            } catch (Exception e) {
                throw new AssertionError("Failed to parse, "+desc+": "+e, e);
            }
            assertEquals(mode.skips() ? expSkip : expRead, actual, desc);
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
            final String desc = desc(xml, chunkSize, useBuffer, mode);
            XMLStreamException e = assertThrows(XMLStreamException.class, () -> {
                try {
                    parse(xml, chunkSize, useBuffer, mode);
                } catch (UncheckedStreamException e2) { // from "getText()", if lazily parsed
                    throw e2.getCause();
                }
            }, desc);
            assertTrue(String.valueOf(e.getMessage()).contains(expMsg),
                    () -> "Expected message with '"+expMsg+"', got '"+e.getMessage()+"'; "+desc);
        });
    }

    /**
     * Verifies line number at the end of document
     *
     * @param template Document with '%' in place of linefeeds
     */
    protected void verifyLineCount(String template, String linefeed) throws Exception
    {
        final int expLine = template.split("%", -1).length;
        final byte[] xml = utf8(template.replace("%", linefeed));

        forAll(ALL_MODES, (chunkSize, useBuffer, mode) -> {
            final AsyncXMLStreamReader<?> sr = createReader(useBuffer, mode);
            int offset = 0;
            int type;

            while ((type = sr.next()) != END_DOCUMENT) {
                if (type == EVENT_INCOMPLETE) {
                    final int len = Math.min(chunkSize, xml.length - offset);
                    if (len == 0) {
                        sr.getInputFeeder().endOfInput();
                    } else {
                        feed(sr, xml, offset, len);
                        offset += len;
                    }
                }
            }
            assertEquals(expLine, sr.getLocationInfo().getCurrentLocation().getLineNumber(),
                    desc(xml, chunkSize, useBuffer, mode));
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

    protected String parse(byte[] xml, int chunkSize, boolean useBuffer, Mode mode) throws XMLStreamException
    {
        final AsyncXMLStreamReader<?> sr = createReader(useBuffer, mode);
        final StringBuilder sb = new StringBuilder();
        int offset = 0;
        int openText = 0; // type of the text event for which closing bracket is yet to be added
        int type;

        while ((type = sr.next()) != END_DOCUMENT) {
            if (type == EVENT_INCOMPLETE) {
                assertTrue(sr.getInputFeeder().needMoreInput(), "Got EVENT_INCOMPLETE, can not feed more input");
                final int len = Math.min(chunkSize, xml.length - offset);
                if (len == 0) {
                    sr.getInputFeeder().endOfInput();
                } else {
                    feed(sr, xml, offset, len);
                    offset += len;
                }
                continue;
            }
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
            appendEvent(sb, sr, type, mode.skips());
        }
        sr.close();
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

    private static String desc(byte[] xml, int chunkSize, boolean useBuffer, Mode mode)
    {
        String doc = new String(xml, StandardCharsets.UTF_8);
        if (doc.length() > 200) {
            doc = doc.substring(0, 200)+"...";
        }
        return "chunk size: "+chunkSize+", "+(useBuffer ? "ByteBuffer" : "byte[]")+", mode: "+mode
                +", document: "+doc;
    }
}

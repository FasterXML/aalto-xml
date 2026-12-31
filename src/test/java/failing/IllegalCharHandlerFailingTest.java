package failing;

import java.io.ByteArrayInputStream;
import java.io.StringReader;

import javax.xml.stream.XMLStreamReader;

import org.junit.jupiter.api.Test;

import com.fasterxml.aalto.AsyncXMLStreamReader;
import com.fasterxml.aalto.stax.StreamReaderImpl;
import com.fasterxml.aalto.util.IllegalCharHandler.ReplacingIllegalCharHandler;

import async.AsyncChunkedTestBase;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Reproducers for [aalto-xml#159]: handling of invalid characters falls through to
 * that of carriage returns, so the replacement character is itself replaced by a linefeed
 * (or space, in attribute values), and line count incremented.
 */
public class IllegalCharHandlerFailingTest extends AsyncChunkedTestBase
{
    // Both within and at the start of text, as these are handled separately
    private final static String XML = "<root a='b\u0001c'>d\u0001e<!--f\u0001g--><?p h\u0001i?>"
            +"<![CDATA[j\u0001k]]><b/>\u0001l</root>";

    @Test
    public void testReplacementFromBytes() throws Exception {
        _verifyReplacement(_bytesReader());
    }

    @Test
    public void testReplacementFromReader() throws Exception {
        _verifyReplacement(_charReader());
    }

    @Test
    public void testReplacementAsyncByteArray() throws Exception {
        _verifyReplacement(_asyncReader(false));
    }

    @Test
    public void testReplacementAsyncByteBuffer() throws Exception {
        _verifyReplacement(_asyncReader(true));
    }

    // Skipping has its own handling: replacement not visible, but line count is

    @Test
    public void testSkippingFromBytes() throws Exception {
        _verifySkipping(_bytesReader());
    }

    @Test
    public void testSkippingFromReader() throws Exception {
        _verifySkipping(_charReader());
    }

    @Test
    public void testSkippingAsyncByteArray() throws Exception {
        _verifySkipping(_asyncReader(false));
    }

    @Test
    public void testSkippingAsyncByteBuffer() throws Exception {
        _verifySkipping(_asyncReader(true));
    }

    private XMLStreamReader _bytesReader() throws Exception {
        return newInputFactory().createXMLStreamReader(new ByteArrayInputStream(utf8(XML)));
    }

    private XMLStreamReader _charReader() throws Exception {
        return newInputFactory().createXMLStreamReader(new StringReader(XML));
    }

    private XMLStreamReader _asyncReader(boolean useBuffer) throws Exception {
        final AsyncXMLStreamReader<?> sr = createReader(useBuffer, Mode.READ);
        final byte[] xml = utf8(XML);
        feed(sr, xml, 0, xml.length);
        sr.getInputFeeder().endOfInput();
        assertTokenType(START_DOCUMENT, sr.next());
        return sr;
    }

    private void _verifyReplacement(XMLStreamReader sr) throws Exception
    {
        _setHandler(sr);
        final StringBuilder sb = new StringBuilder();
        for (int type; (type = sr.next()) != END_DOCUMENT; ) {
            if (type == START_ELEMENT && sr.getAttributeCount() > 0) {
                sb.append(sr.getAttributeValue(0)).append('|');
            } else if (type == PROCESSING_INSTRUCTION) {
                sb.append(sr.getPIData()).append('|');
            } else if (sr.hasText()) {
                sb.append(sr.getText()).append('|');
            }
        }
        sb.append("line ").append(sr.getLocation().getLineNumber());
        // To show all problems on failure, compare all at once
        assertEquals("b*c|d*e|f*g|h*i|j*k|*l|line 1", sb.toString());
    }

    private void _verifySkipping(XMLStreamReader sr) throws Exception
    {
        _setHandler(sr);
        assertTokenType(START_ELEMENT, sr.next());
        // Attribute values are never skipped, so only include what follows
        final int start = sr.getLocation().getLineNumber();
        while (sr.next() != END_DOCUMENT) { }
        assertEquals(0, sr.getLocation().getLineNumber() - start, "Linefeeds after root element");
    }

    // Can only be set via implementation class
    private void _setHandler(XMLStreamReader sr) {
        ((StreamReaderImpl) sr).getConfig().setIllegalCharHandler(new ReplacingIllegalCharHandler('*'));
    }
}

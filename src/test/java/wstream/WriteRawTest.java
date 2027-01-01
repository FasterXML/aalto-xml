package wstream;

import java.io.*;

import javax.xml.stream.XMLStreamReader;

import org.codehaus.stax2.XMLOutputFactory2;
import org.codehaus.stax2.XMLStreamWriter2;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// for [aalto-xml#46]
public class WriteRawTest extends base.BaseTestCase
{
    @Test
    public void testSerialization_failsWithUtf8() throws Exception
    {
        final String TEXT = "Left \u2265 Right";
        final String CONTENT = "<problem>"+TEXT+"</problem>";

        final XMLOutputFactory2 outputFactory = newOutputFactory();
        final ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
        final XMLStreamWriter2 xmlStreamWriter =
                (XMLStreamWriter2) outputFactory.createXMLStreamWriter(byteArrayOutputStream, "utf-8");

        xmlStreamWriter.writeStartElement("example");
        xmlStreamWriter.writeRaw(CONTENT);
        xmlStreamWriter.writeEndElement();
        xmlStreamWriter.close();

        final String xml = byteArrayOutputStream.toString("utf-8");

        XMLStreamReader r = newInputFactory().createXMLStreamReader(new StringReader(xml));
        assertTokenType(START_ELEMENT, r.next());
        assertEquals("example", r.getLocalName());
        assertTokenType(START_ELEMENT, r.next());
        assertEquals("problem", r.getLocalName());
        assertTokenType(CHARACTERS, r.next());
        assertEquals(TEXT, r.getText());
        assertTokenType(END_ELEMENT, r.next());
        assertTokenType(END_ELEMENT, r.next());
        r.close();
    }

    // Lengths chosen to cover buffered, partially buffered and direct writes
    private final static int[] RAW_LENGTHS = { 0, 1, 100, 300, 2000, 4500, 20000 };

    @Test
    public void testRawUtf8() throws Exception {
        _testRaw(ENC_UTF8, "<a>x\u00E9\u20AC</a>");
    }

    @Test
    public void testRawUtf8Surrogates() throws Exception {
        _testRaw(ENC_UTF8, "ab\uD83D\uDE00");
        // odd length, so pairs also get split between internal buffers
        _testRaw(ENC_UTF8, "a\uD83D\uDE00");
    }

    @Test
    public void testRawLatin1() throws Exception {
        _testRaw(ENC_LATIN1, "<a>x\u00E9</a>");
    }

    @Test
    public void testRawAscii() throws Exception {
        _testRaw(ENC_ASCII, "<a>&amp;</a>");
    }

    // Not backed by byte-based writer but by character-based one
    @Test
    public void testRawUtf16() throws Exception {
        _testRaw("UTF-16BE", "<a>x\u00E9\u20AC\uD83D\uDE00</a>");
    }

    private void _testRaw(String enc, String unit) throws Exception
    {
        for (int minLength : RAW_LENGTHS) {
            // only include full units, to keep surrogate pairs intact
            StringBuilder sb = new StringBuilder();
            while (sb.length() < minLength) {
                sb.append(unit);
            }
            final String raw = sb.toString();
            for (int type = 0; type < 3; ++type) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                XMLStreamWriter2 w = (XMLStreamWriter2)
                        newOutputFactory().createXMLStreamWriter(bytes, enc);
                w.writeStartElement("root");
                // Twice, to have different amounts of content buffered
                for (int i = 0; i < 2; ++i) {
                    switch (type) {
                    case 0:
                        w.writeRaw(raw);
                        break;
                    case 1:
                        w.writeRaw("##" + raw + "#", 2, raw.length());
                        break;
                    default:
                        w.writeRaw(("##" + raw + "#").toCharArray(), 2, raw.length());
                    }
                }
                w.writeEndElement();
                w.close();
                assertEquals("<root>" + raw + raw + "</root>", bytes.toString(enc),
                        "encoding " + enc + ", length " + raw.length() + ", type " + type);
            }
        }
    }

    @Test
    public void testRawCompletesSurrogatePair() throws Exception
    {
        for (String enc : new String[] { ENC_UTF8, ENC_LATIN1, ENC_ASCII }) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            XMLStreamWriter2 w = (XMLStreamWriter2)
                    newOutputFactory().createXMLStreamWriter(bytes, enc);
            w.writeStartElement("root");
            w.writeCharacters("\uD83D");
            w.writeRaw("\uDE00<a/>");
            w.writeEndElement();
            w.close();
            String exp = enc.equals(ENC_UTF8) ? "\uD83D\uDE00" : "&#x1f600;";
            assertEquals("<root>" + exp + "<a/></root>", bytes.toString(enc));
        }
    }
}

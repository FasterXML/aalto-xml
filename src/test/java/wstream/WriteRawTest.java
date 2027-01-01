package wstream;

import java.io.*;

import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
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
                XMLStreamWriter2 w = _writer(bytes, enc, false);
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
            XMLStreamWriter2 w = _writer(bytes, enc, false);
            w.writeStartElement("root");
            w.writeCharacters("\uD83D");
            w.writeRaw("\uDE00<a/>");
            w.writeEndElement();
            w.close();
            String exp = enc.equals(ENC_UTF8) ? "\uD83D\uDE00" : "&#x1f600;";
            assertEquals("<root>" + exp + "<a/></root>", bytes.toString(enc));
        }
    }

    /*
    /**********************************************************************
    /* Overloads with "closeOpenStart" [aalto-xml#172]
    /**********************************************************************
     */

    // UTF-16 is handled by character-based writer, others by byte-based ones
    private final static String[] ENCODINGS = { ENC_UTF8, ENC_LATIN1, ENC_ASCII, "UTF-16BE" };

    @Test
    public void testRawWithStartElementOpen() throws Exception
    {
        for (String enc : ENCODINGS) {
            for (boolean repairing : new boolean[] { false, true }) {
                for (int type = 0; type < 3; ++type) {
                    _testRawWithinStartElement(enc, repairing, type);
                    _testRawClosingStartElement(enc, repairing, type);
                }
            }
        }
    }

    private void _testRawWithinStartElement(String enc, boolean repairing, int type) throws Exception
    {
        final String exp = "<root\n  a=\"1\"\n  b=\"2\"\n><leaf\n  c=\"3\"\n/>\n</root>";
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        XMLStreamWriter2 w = _writer(bytes, enc, repairing);
        w.writeStartElement("root");
        _writeRaw(w, type, "\n ", false);
        w.writeAttribute("a", "1");
        _writeRaw(w, type, "\n ", false);
        w.writeAttribute("b", "2");
        _writeRaw(w, type, "\n", false);
        w.writeEmptyElement("leaf");
        _writeRaw(w, type, "\n ", false);
        w.writeAttribute("c", "3");
        _writeRaw(w, type, "\n", false);
        // closes the empty element
        w.writeCharacters("\n");
        // nothing open, written as regular raw content
        _writeRaw(w, type, "", false);
        w.writeEndElement();
        w.close();
        assertEquals(exp, bytes.toString(enc),
                "encoding " + enc + ", repairing " + repairing + ", type " + type);
    }

    private void _testRawClosingStartElement(String enc, boolean repairing, int type) throws Exception
    {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        XMLStreamWriter2 w = _writer(bytes, enc, repairing);
        w.writeStartElement("root");
        _writeRaw(w, type, "<x/>", true);
        try {
            w.writeAttribute("a", "1");
            fail("Should not allow attribute after start element closed");
        } catch (XMLStreamException e) {
            verifyException(e, "start element");
        }
        w.writeEmptyElement("leaf");
        _writeRaw(w, type, "y", true);
        w.writeEndElement();
        // and no effect if there is no open start element
        _writeRaw(w, type, "\n", true);
        w.close();
        assertEquals("<root><x/><leaf/>y</root>\n", bytes.toString(enc),
                "encoding " + enc + ", repairing " + repairing + ", type " + type);
    }

    @Test
    public void testRawBeforeNamespaceDeclaration() throws Exception
    {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        XMLStreamWriter2 w = _writer(bytes, ENC_UTF8, false);
        w.writeStartElement("p", "root", "urn:p");
        w.writeRaw("\n ", false);
        w.writeNamespace("p", "urn:p");
        w.writeRaw("\n ", false);
        w.writeAttribute("p", "urn:p", "a", "1");
        // end element also has to complete the start tag
        w.writeEndElement();
        w.close();
        assertEquals("<p:root\n  xmlns:p=\"urn:p\"\n  p:a=\"1\"/>", bytes.toString(ENC_UTF8));
    }

    // Without open start element there is no difference between overloads
    @Test
    public void testRawNotClosingOutsideStartElement() throws Exception
    {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        XMLStreamWriter2 w = _writer(bytes, ENC_UTF8, false);
        w.writeRaw("<!--x-->", false);
        w.writeStartElement("root");
        w.writeCharacters("a");
        w.writeRaw("<b/>", false);
        w.writeEndElement();
        w.writeRaw("\n", false);
        w.close();
        assertEquals("<!--x--><root>a<b/></root>\n", bytes.toString(ENC_UTF8));
    }

    @Test
    public void testRawUnpairedSurrogateWithinStartElement() throws Exception
    {
        XMLStreamWriter2 w = _writer(new ByteArrayOutputStream(), ENC_UTF8, false);
        w.writeStartElement("root");
        w.writeRaw("\uD83D", false);
        try {
            w.writeEndElement();
            fail("Should not ignore unpaired surrogate");
        } catch (XMLStreamException e) {
            verifyException(e, "surrogate");
        }
    }

    // Failure to close empty element must not leave it open
    @Test
    public void testUnpairedSurrogateWithinEmptyElement() throws Exception
    {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        XMLStreamWriter2 w = _writer(bytes, ENC_UTF8, false);
        w.writeStartElement("root");
        w.writeEmptyElement("leaf");
        w.writeRaw("\uD83D", false);
        try {
            w.writeCharacters("x");
            fail("Should not ignore unpaired surrogate");
        } catch (XMLStreamException e) {
            verifyException(e, "surrogate");
        }
        w.writeEndElement();
        w.close();
        assertEquals("<root><leaf</root>", bytes.toString(ENC_UTF8));
    }

    // Raw content must not complete surrogate pair started by attribute value
    @Test
    public void testUnpairedSurrogateInAttributeValue() throws Exception
    {
        for (String enc : new String[] { ENC_UTF8, ENC_LATIN1, ENC_ASCII }) {
            // short values are handled separately from ones that do not fit in buffers
            for (int length : new int[] { 0, 10, 5000 }) {
                StringBuilder sb = new StringBuilder();
                while (sb.length() < length) {
                    sb.append('x');
                }
                XMLStreamWriter2 w = _writer(new ByteArrayOutputStream(), enc, false);
                w.writeStartElement("root");
                try {
                    w.writeAttribute("a", sb.append('\uD83D').toString());
                    fail("Should not ignore unpaired surrogate: encoding " + enc + ", length " + length);
                } catch (XMLStreamException e) {
                    verifyException(e, "surrogate");
                }
            }
        }
    }

    private XMLStreamWriter2 _writer(OutputStream out, String enc, boolean repairing)
        throws XMLStreamException
    {
        XMLOutputFactory2 f = newOutputFactory();
        f.setProperty(XMLOutputFactory.IS_REPAIRING_NAMESPACES, repairing);
        return (XMLStreamWriter2) f.createXMLStreamWriter(out, enc);
    }

    private void _writeRaw(XMLStreamWriter2 w, int type, String raw, boolean closeOpenStart)
        throws XMLStreamException
    {
        switch (type) {
        case 0:
            w.writeRaw(raw, closeOpenStart);
            break;
        case 1:
            w.writeRaw("##" + raw + "#", 2, raw.length(), closeOpenStart);
            break;
        default:
            w.writeRaw(("##" + raw + "#").toCharArray(), 2, raw.length(), closeOpenStart);
        }
    }
}

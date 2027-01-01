package stax2.wstream;

import java.io.*;

import javax.xml.stream.*;

import org.codehaus.stax2.*;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * This test checks to see that text/attribute value escaping is
 * working properly.
 */
public class TestEscaping
    extends BaseWriterTest
{
    /**
     * This test checks that even though it's 'wrong' to use non-URL/URI
     * namespace URIs, it's not a fatal error; and that the 'uri' value
     * should come back as it was written out.
     */
    @Test
    public void testBrokenNsURLs()
        throws XMLStreamException
    {
        final String BROKEN_URL1 = "<tag>";
        final String BROKEN_URL2 = "\"";
        final String BROKEN_URL3 = "x&";

        StringWriter strw = new StringWriter();
        XMLStreamWriter2 w = getNonRepairingWriter(strw, true);
            
        w.writeStartDocument();
        w.writeStartElement("", "test", "");
        w.writeNamespace("ns", BROKEN_URL1);
        w.writeStartElement("", "test", "");
        w.writeNamespace("ns", BROKEN_URL2);
        w.writeStartElement("", "test", "");
        w.writeNamespace("ns", BROKEN_URL3);
        
        w.writeEndElement();
        w.writeEndElement();
        w.writeEndElement();
        
        w.writeEndDocument();
        w.close();
        
        // And then let's parse and verify it all:

        String input = strw.toString();

        XMLStreamReader sr = constructNsStreamReader(input, true);
        assertTokenType(START_DOCUMENT, sr.getEventType());
        
        assertTokenType(START_ELEMENT, sr.next());
        assertEquals("test", sr.getLocalName());
        assertEquals(1, sr.getNamespaceCount());
        assertEquals("ns", sr.getNamespacePrefix(0));
        assertEquals(BROKEN_URL1, sr.getNamespaceURI(0));
        
        assertTokenType(START_ELEMENT, sr.next());
        assertEquals("test", sr.getLocalName());
        assertEquals(1, sr.getNamespaceCount());
        assertEquals("ns", sr.getNamespacePrefix(0));
        assertEquals(BROKEN_URL2, sr.getNamespaceURI(0));

        assertTokenType(START_ELEMENT, sr.next());
        assertEquals("test", sr.getLocalName());
        assertEquals(1, sr.getNamespaceCount());
        assertEquals("ns", sr.getNamespacePrefix(0));
        assertEquals(BROKEN_URL3, sr.getNamespaceURI(0));
        
        assertTokenType(END_ELEMENT, sr.next());
        assertTokenType(END_ELEMENT, sr.next());
        assertTokenType(END_ELEMENT, sr.next());
        
        assertTokenType(END_DOCUMENT, sr.next());
        
        sr.close();
    }

    @Test
    public void testLatin1Quoting()
        throws XMLStreamException
    {
        final String TEXT = "ab\u00A0cd\tef\u00D8gh\u3c00...";

        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        XMLStreamWriter2 w = getNonRepairingWriter(bos, "ISO-8859-1", true);

        w.writeStartDocument();
        w.writeStartElement("root");
        w.writeCharacters(TEXT);
        w.writeEndElement();
        w.writeEndDocument();
        w.close();

        InputStream in = new ByteArrayInputStream(bos.toByteArray());
        XMLStreamReader sr = constructNsStreamReader(in, true);
        assertTokenType(START_DOCUMENT, sr.getEventType());
        assertTokenType(START_ELEMENT, sr.next());
        assertEquals("root", sr.getLocalName());
        assertTokenType(CHARACTERS, sr.next());

        assertEquals(TEXT, sr.getText());

        assertTokenType(END_ELEMENT, sr.next());
    }

    @Test
    public void testAsciiQuoting()
        throws XMLStreamException
    {
        final String TEXT = "ab\u00A0cd\tef\u00D8gh\u3c00...";

        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        XMLStreamWriter2 w = getNonRepairingWriter(bos, "US-ASCII", true);

        w.writeStartDocument();
        w.writeStartElement("root");
        w.writeCharacters(TEXT);
        w.writeEndElement();
        w.writeEndDocument();
        w.close();

        InputStream in = new ByteArrayInputStream(bos.toByteArray());
        XMLStreamReader sr = constructNsStreamReader(in, true);
        assertTokenType(START_DOCUMENT, sr.getEventType());
        assertTokenType(START_ELEMENT, sr.next());
        assertEquals("root", sr.getLocalName());
        assertTokenType(CHARACTERS, sr.next());

        assertEquals(TEXT, sr.getText());

        assertTokenType(END_ELEMENT, sr.next());
    }

    @Test
    public void testLinefeedQuoting() throws Exception
    {
        final String EXP = "<root>a\nb&#xd;c</root>";

        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        XMLStreamWriter2 w = getNonRepairingWriter(bos, "US-ASCII", true);
        w.writeStartElement("root");
        w.writeCharacters("a\nb\rc");
        w.writeEndElement();
        w.writeEndDocument();
        w.close();

        assertEquals(EXP, bos.toString("UTF-8"));

        StringWriter strw = new StringWriter();
        w = getNonRepairingWriter(strw, "US-ASCII", true);
        w.writeStartElement("root");
        w.writeCharacters("a\nb\rc");
        w.writeEndElement();
        w.writeEndDocument();
        w.close();

        assertEquals(EXP, strw.toString());
    }

    // Includes 2- and 3-byte UTF-8 characters as well as a surrogate pair
    private final static String MIXED_CONTENT =
        "a<b>&c]]> \"d\" 'e' \u00A0\u00E9 \u0531 \u20AC \uD83D\uDE00 end";

    /**
     * Uses varying amount of padding to move content around, and across,
     * boundaries of output and copy buffers.
     */
    @Test
    public void testMixedTextAcrossBuffers() throws Exception
    {
        for (String enc : WRITER_ENCODINGS) {
            for (int padding : new int[] { 0, 400, 1990, 3960, 3980, 3995, 9000 }) {
                final String text = _padding(padding) + MIXED_CONTENT + _padding(padding);
                for (int i = 0; i < 2; ++i) {
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    XMLStreamWriter2 w = getNonRepairingWriter(bos, enc, true);
                    w.writeStartDocument(enc, "1.0");
                    w.writeStartElement("root");
                    if (i == 0) {
                        w.writeCharacters(text);
                    } else {
                        w.writeCharacters(("##" + text + "#").toCharArray(), 2, text.length());
                    }
                    w.writeEndElement();
                    w.writeEndDocument();
                    w.close();

                    XMLStreamReader sr = constructNsStreamReader(
                            new ByteArrayInputStream(bos.toByteArray()), true);
                    assertTokenType(START_ELEMENT, sr.next());
                    assertEquals(text, sr.getElementText(), "encoding " + enc + ", padding " + padding);
                    sr.close();
                }
            }
        }
    }

    @Test
    public void testMixedAttributesAcrossBuffers() throws Exception
    {
        final String special = MIXED_CONTENT + "\t\r\n";
        for (String enc : WRITER_ENCODINGS) {
            for (int padding : new int[] { 0, 400, 1990, 3960, 3980, 3995, 9000 }) {
                final String value = _padding(padding) + special + _padding(padding);
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                XMLStreamWriter2 w = getNonRepairingWriter(bos, enc, true);
                w.writeStartDocument(enc, "1.0");
                w.writeStartElement("root");
                w.writeAttribute("first", value);
                w.writeAttribute("empty", "");
                w.writeAttribute("second", value);
                w.writeEndElement();
                w.writeEndDocument();
                w.close();

                XMLStreamReader sr = constructNsStreamReader(
                        new ByteArrayInputStream(bos.toByteArray()), true);
                assertTokenType(START_ELEMENT, sr.next());
                assertEquals(3, sr.getAttributeCount());
                assertEquals(value, sr.getAttributeValue(0), "encoding " + enc + ", padding " + padding);
                assertEquals("", sr.getAttributeValue(1));
                assertEquals(value, sr.getAttributeValue(2));
                sr.close();
            }
        }
    }

    @Test
    public void testInvalidCharacters() throws Exception
    {
        for (String enc : WRITER_ENCODINGS) {
            for (String bad : new String[] { "a\u0000b", "a\u0001b" }) {
                for (int type : new int[] { CHARACTERS, ATTRIBUTE, CDATA, COMMENT, PROCESSING_INSTRUCTION }) {
                    XMLStreamWriter2 w = getNonRepairingWriter(new ByteArrayOutputStream(), enc, true);
                    verifyException(_writeFailing(w, type, bad), "Invalid");
                }
            }
        }
    }

    /**
     * Character entities can not be used in CDATA, comments or processing
     * instructions, so characters must be supported by encoding.
     */
    @Test
    public void testNonEscapableCharacters() throws Exception
    {
        for (int type : new int[] { CDATA, COMMENT, PROCESSING_INSTRUCTION }) {
            for (String content : new String[] { "x\u00E9", "x\u20AC" }) {
                _verifyNonEscapable("US-ASCII", type, content, "character entit");
            }
            _verifyNonEscapable("ISO-8859-1", type, "x\u20AC", "character entit");
            _verifyNonEscapable("US-ASCII", type, "x\uD83D\uDE00", "surrogate");
            _verifyNonEscapable("ISO-8859-1", type, "x\uD83D\uDE00", "surrogate");
        }
    }

    private void _verifyNonEscapable(String enc, int type, String content, String msg)
        throws XMLStreamException
    {
        verifyException(_writeFailing(getNonRepairingWriter(new ByteArrayOutputStream(), enc, true),
                type, content), msg);
        verifyException(_writeFailing(getNonRepairingWriter(new StringWriter(), enc, true),
                type, content), msg);
    }

    /**
     * Surrogate pairs must be written as a single character entity, if they
     * need to be escaped, even if pair is split between internal buffers.
     */
    @Test
    public void testSurrogatePairs() throws Exception
    {
        StringBuilder pairs = new StringBuilder();
        StringBuilder entities = new StringBuilder();
        for (int i = 0; i < 5000; ++i) {
            pairs.append("\uD83D\uDE00");
            entities.append("&#x1f600;");
        }
        for (String enc : new String[] { "UTF-8", "ISO-8859-1", "US-ASCII" }) {
            final String escaped = (enc.equals("UTF-8") ? pairs : entities).toString();
            // With both even and odd offsets
            for (String prefix : new String[] { "", "x" }) {
                final String content = prefix + pairs;
                final String exp = "<root attr=\"" + prefix + escaped + "\">"
                        + prefix + escaped + "</root>";
                for (int i = 0; i < 2; ++i) {
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    StringWriter strw = new StringWriter();
                    XMLStreamWriter2 w = (i == 0) ? getNonRepairingWriter(bos, enc, true)
                            : getNonRepairingWriter(strw, enc, true);
                    w.writeStartElement("root");
                    w.writeAttribute("attr", content);
                    w.writeCharacters(content);
                    w.writeEndElement();
                    w.close();
                    assertEquals(exp, (i == 0) ? bos.toString(enc) : strw.toString());
                }
            }
        }
    }

    /**
     * Byte-backed writers allow splitting pairs between calls; char-backed ones
     * do not, if characters need to be escaped.
     */
    @Test
    public void testSurrogatePairSplitBetweenCalls() throws Exception
    {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        XMLStreamWriter2 w = getNonRepairingWriter(bos, "US-ASCII", true);
        w.writeStartElement("root");
        w.writeCharacters("a\uD83D");
        w.writeCharacters("");
        w.writeCharacters("\uDE00b");
        w.writeEndElement();
        w.close();
        assertEquals("<root>a&#x1f600;b</root>", bos.toString("US-ASCII"));

        StringWriter strw = new StringWriter();
        XMLStreamWriter2 w2 = getNonRepairingWriter(strw, "US-ASCII", true);
        w2.writeStartElement("root");
        verifyException(assertThrows(XMLStreamException.class, () -> w2.writeCharacters("a\uD83D")),
                "Unpaired surrogate");
        verifyException(assertThrows(XMLStreamException.class,
                () -> w2.writeCharacters(new char[] { '\uD83D', '\uDE00' }, 0, 1)),
                "Unpaired surrogate");
        // Failure does not affect output that follows
        w2.writeCharacters("b");
        w2.writeEndElement();
        w2.close();
        assertEquals("<root>ab</root>", strw.toString());
    }

    @Test
    public void testUnpairedSurrogates() throws Exception
    {
        for (int i = 0; i < 2; ++i) {
            for (int type : new int[] { CHARACTERS, ATTRIBUTE }) {
                // second half missing, or without first half
                for (String content : new String[] { "\uD83Dx", "\uDE00x" }) {
                    XMLStreamWriter2 w = _asciiWriter(i == 0);
                    assertNotNull(_writeFailing(w, type, content));
                }
            }
        }
        // For byte-backed writer, reported when something else is written
        XMLStreamWriter2 w = _asciiWriter(true);
        w.writeStartElement("root");
        w.writeCharacters("a\uD83D");
        verifyException(assertThrows(XMLStreamException.class, () -> w.writeEndElement()),
                "Unpaired surrogate");
        verifyException(_writeFailing(_asciiWriter(false), ATTRIBUTE, "a\uD83D"), "Unpaired surrogate");
    }

    /**
     * Failure to write the end tag of root element must not prevent closing
     */
    @Test
    public void testCloseAfterFailedEndTag() throws Exception
    {
        // First: explicit end element fails
        XMLStreamWriter2 w = _asciiWriter(true);
        w.writeStartElement("root");
        w.writeCharacters("a\uD83D");
        verifyException(assertThrows(XMLStreamException.class, () -> w.writeEndElement()),
                "Unpaired surrogate");
        w.close();

        // Then: implicit one, by close() itself
        final boolean[] closed = new boolean[1];
        XMLStreamWriter2 w2 = getNonRepairingWriter(new ByteArrayOutputStream() {
            @Override
            public void close() { closed[0] = true; }
        }, "US-ASCII", true);
        w2.writeStartElement("root");
        w2.writeStartElement("leaf");
        w2.writeEndElement();
        w2.writeCharacters("a\uD83D");
        verifyException(assertThrows(XMLStreamException.class, () -> w2.closeCompletely()),
                "Unpaired surrogate");
        w2.closeCompletely();
        assertTrue(closed[0]);
    }

    private XMLStreamWriter2 _asciiWriter(boolean byteBacked) throws XMLStreamException
    {
        return byteBacked ? getNonRepairingWriter(new ByteArrayOutputStream(), "US-ASCII", true)
                : getNonRepairingWriter(new StringWriter(), "US-ASCII", true);
    }

    private XMLStreamException _writeFailing(XMLStreamWriter2 w, int type, String content)
        throws XMLStreamException
    {
        w.writeStartElement("root");
        return assertThrows(XMLStreamException.class, () -> {
            switch (type) {
            case CHARACTERS:
                w.writeCharacters(content);
                break;
            case ATTRIBUTE:
                w.writeAttribute("attr", content);
                break;
            case CDATA:
                w.writeCData(content);
                break;
            case COMMENT:
                w.writeComment(content);
                break;
            default:
                w.writeProcessingInstruction("pi", content);
            }
        }, "encoding " + w.getEncoding() + ", type " + tokenTypeDesc(type));
    }

    private static String _padding(int length)
    {
        StringBuilder sb = new StringBuilder(length);
        while (sb.length() < length) {
            sb.append((char) ('a' + (sb.length() % 26)));
        }
        return sb.toString();
    }
}

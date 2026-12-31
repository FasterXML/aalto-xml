package stream;

import java.io.ByteArrayInputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;

import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests for [aalto-xml#160]: characters of namespace URIs are to be validated, decoded
 * the same way as those of other attributes.
 */
public class NamespaceInvalidChars160Test extends base.BaseTestCase
{
    @Test
    public void testUnpairedSurrogateFromReader() throws Exception {
        _verifyFails("\uD83D", false);
        _verifyFails("\uDE00", false);
    }

    @Test
    public void testInvalidCharsFromReader() throws Exception {
        for (String str : new String[] { "\uFFFE", "\uFFFF", "\u0001", "\u0000", "<" }) {
            _verifyFails(str, false);
        }
    }

    @Test
    public void testInvalidCharsFromBytes() throws Exception {
        for (String str : new String[] { "\uFFFE", "\uFFFF", "\u0001", "\u0000", "<" }) {
            _verifyFails(str, true);
        }
    }

    private void _verifyFails(String invalid, boolean useBytes) throws Exception
    {
        for (String name : new String[] { "attr", "xmlns", "xmlns:ns" }) {
            final XMLStreamReader sr = _reader("<root "+name+"='a"+invalid+"b'/>", useBytes);
            assertThrows(XMLStreamException.class, () -> sr.next(), "Attribute: "+name);
        }
    }

    // Surrogate pairs need room for 2 characters: try around size of the initial buffer (60)
    @Test
    public void testValidMultiByteChars() throws Exception
    {
        final StringBuilder prefix = new StringBuilder();
        for (int i = 0; i < 130; ++i) {
            for (String str : new String[] { "\u00E9\"&#x1F600;\u4567", "\uD83D\uDE00\uFFFD" }) {
                final String xml = "<root xmlns='"+prefix+str+"'/>";
                final String exp = prefix+str.replace("&#x1F600;", "\uD83D\uDE00");
                _verifyURI(_reader(xml, false), exp);
                _verifyURI(_reader(xml, true), exp);
            }
            prefix.append((char) ('a' + i % 26));
        }
    }

    // Used to be decoded as UTF-8
    @Test
    public void testNonAsciiInLatin1() throws Exception
    {
        final byte[] xml = "<?xml version='1.0' encoding='ISO-8859-1'?><root xmlns='\u00E9\u00FF'/>"
                .getBytes(StandardCharsets.ISO_8859_1);
        _verifyURI(newInputFactory().createXMLStreamReader(new ByteArrayInputStream(xml)), "\u00E9\u00FF");
    }

    private void _verifyURI(XMLStreamReader sr, String exp) throws Exception
    {
        assertTokenType(START_ELEMENT, sr.next());
        assertEquals(exp, sr.getNamespaceURI());
    }

    private XMLStreamReader _reader(String xml, boolean useBytes) throws Exception
    {
        return useBytes
                ? newInputFactory().createXMLStreamReader(
                        new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)))
                : newInputFactory().createXMLStreamReader(new StringReader(xml));
    }
}

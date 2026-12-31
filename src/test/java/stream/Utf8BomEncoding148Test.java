package stream;

import java.io.ByteArrayInputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import javax.xml.stream.*;

import org.codehaus.stax2.XMLInputFactory2;
import org.codehaus.stax2.io.Stax2ByteArraySource;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// [aalto-xml#148] Declared encoding must not override UTF-8 BOM
public class Utf8BomEncoding148Test extends base.BaseTestCase
{
    private static final String BOM = "\uFEFF";

    private final XMLInputFactory2 F = newInputFactory();

    @Test
    public void testConflictingEncoding() throws Exception
    {
        // First two handled by Utf8Scanner, others by ReaderScanner
        for (String enc : new String[] { "ISO-8859-1", "US-ASCII", "windows-1252", "ISO-8859-2" }) {
            // Rejected regardless of whether content has non-ASCII characters
            for (String text : new String[] { "\u00E9", "abc" }) {
                byte[] doc = _doc(BOM, enc, text, StandardCharsets.UTF_8);
                for (boolean stream : new boolean[] { true, false }) {
                    try {
                        XMLStreamReader sr = _reader(doc, stream);
                        sr.close();
                        fail("Should not pass for declared encoding '"+enc+"'");
                    } catch (XMLStreamException e) {
                        verifyException(e, "Declared encoding '"+enc
                                +"' conflicts with UTF-8 byte order mark");
                    }
                }
            }
        }
    }

    @Test
    public void testMatchingEncoding() throws Exception
    {
        // Last one is a legacy alias JDK supports
        for (String enc : new String[] { "UTF-8", "utf-8", "UTF8", "unicode-1-1-utf-8" }) {
            _verifyText(_doc(BOM, enc, "\u00E9", StandardCharsets.UTF_8));
        }
        // and with no declared encoding, or no declaration at all
        _verifyText((BOM+"<?xml version='1.0'?><root>\u00E9</root>").getBytes(StandardCharsets.UTF_8));
        _verifyText((BOM+"<root>\u00E9</root>").getBytes(StandardCharsets.UTF_8));
    }

    // Check must not affect documents with other BOMs, or without one.
    // NOTE: only `InputStream` input as byte array sources fail for encodings that
    // need `ReaderScanner` (unrelated to BOM handling)
    @Test
    public void testNonUtf8Documents() throws Exception
    {
        _verifyText(true, _doc("", "ISO-8859-1", "\u00E9", StandardCharsets.ISO_8859_1));
        _verifyText(true, _doc("", "windows-1252", "\u00E9", Charset.forName("windows-1252")));
        _verifyText(true, _doc(BOM, "UTF-16", "\u00E9", StandardCharsets.UTF_16BE));
        _verifyText(true, _doc(BOM, "UTF-16", "\u00E9", StandardCharsets.UTF_16LE));
    }

    private void _verifyText(byte[] doc) throws Exception
    {
        _verifyText(true, doc);
        _verifyText(false, doc);
    }

    private void _verifyText(boolean stream, byte[] doc) throws Exception
    {
        XMLStreamReader sr = _reader(doc, stream);
        assertTokenType(START_ELEMENT, sr.next());
        assertTokenType(CHARACTERS, sr.next());
        assertEquals("\u00E9", sr.getText());
        assertTokenType(END_ELEMENT, sr.next());
        sr.close();
    }

    private static byte[] _doc(String bom, String enc, String text, Charset cs) {
        return (bom+"<?xml version='1.0' encoding='"+enc+"'?><root>"+text+"</root>").getBytes(cs);
    }

    private XMLStreamReader _reader(byte[] doc, boolean stream) throws XMLStreamException {
        return stream ? F.createXMLStreamReader(new ByteArrayInputStream(doc))
                : F.createXMLStreamReader(new Stax2ByteArraySource(doc, 0, doc.length));
    }
}

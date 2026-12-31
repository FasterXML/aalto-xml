package stream;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.codehaus.stax2.io.Stax2ByteArraySource;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// [aalto-xml#153] Decoders must stop at the end of the slice and never recycle it.
public class ByteArraySource153Test extends base.BaseTestCase
{
    @Test
    public void testByteArrayWithJdkDecoder() throws Exception
    {
        _verifySlice("windows-1252", "\u20AC");
        _verifySlice("ISO-8859-2", "\u0141");
        _verifySlice("UTF-16BE", "\u03BB");
        _verifySlice("UTF-16LE", "\u03BB");
    }

    @Test
    public void testByteArrayWithUtf32Reader() throws Exception
    {
        _verifySlice("UTF-32BE", "\uD834\uDD1E");
        _verifySlice("UTF-32LE", "\uD834\uDD1E");
    }

    private void _verifySlice(String enc, String text) throws Exception
    {
        byte[] doc = ("<?xml version='1.0' encoding='"+enc+"'?><root>"+text+"</root>").getBytes(enc);
        // Large enough to be reused as the input buffer for a subsequent stream.
        byte[] buffer = new byte[4096];
        System.arraycopy(doc, 0, buffer, 7, doc.length);
        byte[] original = buffer.clone();
        XMLStreamReader sr = getInputFactory().createXMLStreamReader(
                new Stax2ByteArraySource(buffer, 7, doc.length));
        assertTokenType(START_ELEMENT, sr.next());
        assertEquals(text, sr.getElementText());
        assertTokenType(END_DOCUMENT, sr.next());
        sr.close();

        sr = getInputFactory().createXMLStreamReader(
                new ByteArrayInputStream("<other/>".getBytes(StandardCharsets.UTF_8)));
        assertTokenType(START_ELEMENT, sr.next());
        sr.close();
        assertArrayEquals(original, buffer, enc);
    }

    @Test
    public void testDeclarationOnly() throws Exception
    {
        // No bytes left for the decoder after bootstrapping.
        byte[] doc = "<?xml version='1.0' encoding='windows-1252'?>".getBytes(StandardCharsets.US_ASCII);
        XMLStreamReader sr = getInputFactory().createXMLStreamReader(
                new Stax2ByteArraySource(doc, 0, doc.length));
        assertThrows(XMLStreamException.class, sr::next);
        sr.close();
    }

    @Test
    public void testTruncatedUtf32Slice() throws Exception
    {
        byte[] doc = "<root/>".getBytes("UTF-32LE");
        byte[] original = doc.clone();
        for (int missing = 1; missing <= 3; ++missing) {
            XMLStreamReader sr = getInputFactory().createXMLStreamReader(
                    new Stax2ByteArraySource(doc, 0, doc.length - missing));
            XMLStreamException e = assertThrows(XMLStreamException.class, sr::next);
            verifyException(e, "Unexpected EOF in the middle of a 4-byte UTF-32 char");
            sr.close();
            assertArrayEquals(original, doc);
        }
    }
}

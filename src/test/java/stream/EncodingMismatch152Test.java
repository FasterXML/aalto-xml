package stream;

import java.io.ByteArrayInputStream;
import java.nio.charset.Charset;

import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.codehaus.stax2.XMLInputFactory2;
import org.codehaus.stax2.io.Stax2ByteArraySource;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// [aalto-xml#152] Check declarations before selecting a decoder for UTF-16/32 input.
public class EncodingMismatch152Test extends base.BaseTestCase
{
    private final XMLInputFactory2 F = newInputFactory();

    @Test
    public void testSingleByteDeclarations() throws Exception
    {
        for (String physical : new String[] { "UTF-16BE", "UTF-16LE", "UTF-32BE", "UTF-32LE" }) {
            int width = physical.startsWith("UTF-16") ? 2 : 4;
            for (String bom : new String[] { "", "\uFEFF" }) {
                for (String enc : new String[] { "windows-1252", "ISO-8859-2", "Cp1252" }) {
                    byte[] doc = _doc(bom, physical, enc);
                    String problem = "Declared encoding '"+enc+"' uses 1 bytes per character;"
                            +" but physical encoding appeared to use "+width;
                    verifyException(assertThrows(XMLStreamException.class,
                            () -> F.createXMLStreamReader(new ByteArrayInputStream(doc))), problem);
                    verifyException(assertThrows(XMLStreamException.class,
                            () -> F.createXMLStreamReader(new Stax2ByteArraySource(doc, 0, doc.length))), problem);
                }
            }
        }
    }

    @Test
    public void testMatchingAliases() throws Exception
    {
        for (String bom : new String[] { "", "\uFEFF" }) {
            _verifyText(bom, "UTF-16LE", "UnicodeLittle");
            _verifyText(bom, "UTF-16BE", "UnicodeBigUnmarked");
            _verifyText(bom, "UTF-32LE", "X-UTF-32LE");
            _verifyText(bom, "UTF-32BE", "X-UTF-32BE");
            _verifyText(bom, "UTF-16LE", "Unicode");
            _verifyText(bom, "UTF-16BE", "Unicode");
            _verifyText(bom, "UTF-32LE", "X-UTF-32LE-BOM");
            _verifyText(bom, "UTF-32BE", "X-UTF-32BE-BOM");
        }
    }

    @Test
    public void testAliasesWithWrongByteOrder() throws Exception
    {
        for (String bom : new String[] { "", "\uFEFF" }) {
            for (String enc : new String[] { "X-UTF-16LE", "UnicodeLittleUnmarked", "UnicodeLittle" }) {
                _verifyFail(bom, "UTF-16BE", enc, "has different endianness (little endian)");
            }
            for (String enc : new String[] { "X-UTF-16BE", "UnicodeBigUnmarked" }) {
                _verifyFail(bom, "UTF-16LE", enc, "has different endianness (big endian)");
            }
            for (String enc : new String[] { "X-UTF-32LE", "X-UTF-32LE-BOM" }) {
                _verifyFail(bom, "UTF-32BE", enc, "has different endianness (little endian)");
            }
            for (String enc : new String[] { "X-UTF-32BE", "X-UTF-32BE-BOM" }) {
                _verifyFail(bom, "UTF-32LE", enc, "has different endianness (big endian)");
            }
        }
    }

    @Test
    public void testAliasesWithWrongWidth() throws Exception
    {
        for (String bom : new String[] { "", "\uFEFF" }) {
            for (String enc : new String[] { "Unicode", "X-UTF-16LE", "UnicodeLittle" }) {
                _verifyFail(bom, "UTF-32LE", enc,
                        "uses 2 bytes per character; but physical encoding appeared to use 4");
            }
            for (String enc : new String[] { "X-UTF-32BE", "X-UTF-32BE-BOM" }) {
                _verifyFail(bom, "UTF-16BE", enc,
                        "uses 4 bytes per character; but physical encoding appeared to use 2");
            }
        }
    }

    // Error should refer to encoding by name used in the document
    private void _verifyFail(String bom, String physical, String enc, String problem) throws Exception
    {
        byte[] doc = _doc(bom, physical, enc);
        verifyException(assertThrows(XMLStreamException.class,
                () -> F.createXMLStreamReader(new ByteArrayInputStream(doc))),
                "Declared encoding '"+enc+"' "+problem);
    }

    private void _verifyText(String bom, String physical, String enc) throws Exception
    {
        XMLStreamReader sr = F.createXMLStreamReader(new ByteArrayInputStream(_doc(bom, physical, enc)));
        try {
            assertEquals(enc, sr.getCharacterEncodingScheme());
            assertTokenType(START_ELEMENT, sr.next());
            assertEquals("\u00E9", sr.getElementText());
            assertTokenType(END_DOCUMENT, sr.next());
        } finally {
            sr.close();
        }
    }

    private static byte[] _doc(String bom, String physical, String enc) {
        return (bom+"<?xml version='1.0' encoding='"+enc+"'?><root>\u00E9</root>")
                .getBytes(Charset.forName(physical));
    }
}

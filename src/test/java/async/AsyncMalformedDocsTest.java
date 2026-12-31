package async;

import java.nio.charset.StandardCharsets;
import java.util.Set;

import javax.xml.stream.XMLStreamException;

import org.junit.jupiter.api.Test;

import com.fasterxml.aalto.AsyncXMLStreamReader;

import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests that verify that malformed documents are reported with expected exception,
 * regardless of how input is split.
 */
public class AsyncMalformedDocsTest extends AsyncChunkedTestBase
{
    private final static String ENTITY_TOO_BIG = "value higher than max allowed";
    private final static String ENTITY_NOT_DEC = "expected a digit (0 - 9) for character entity";
    private final static String ENTITY_NOT_HEX = "expected a hex digit (0-9a-fA-F) for character entity";
    private final static String NOT_NAME_START = "expected a name start character";

    @Test
    public void testStartElement() throws Exception
    {
        verifyFails("<1root/>", NOT_NAME_START);
        verifyFails("<root 1a='x'/>", NOT_NAME_START);
        verifyFails("<root a='1'b='2'/>", "expected space, or '>' or \"/>\"");
        verifyFails("<root=/>", "expected space, or '>' or \"/>\"");
        verifyFails("<root a/>", "expected '='");
        verifyFails("<root a '1'/>", "expected '='");
        verifyFails("<root a=1/>", "Expected a quote");
        verifyFails("<root / >", "expected '>'");
        verifyFails("<root a='1' a='2'/>", "Duplicate attributes \"a\"");
        verifyFails("<root a='<'/>", "'<' not allowed in attribute value");
        verifyFails("<root a='&general;'/>", "Unexpanded ENTITY_REFERENCE (general) in attribute value");
        verifyFails("<root a='&amp '/>", "expected ';' following entity name (\"amp\")");
    }

    @Test
    public void testNamespaces() throws Exception
    {
        verifyFails("<ns:root/>", "Unbound namespace prefix 'ns' (for element name 'ns:root')");
        verifyFails("<root ns:a='1'/>", "Unbound namespace prefix 'ns' (for attribute name 'ns:a')");
        // no longer in scope
        verifyFails("<root><a xmlns:ns='urn'/><ns:b/></root>", "Unbound namespace prefix 'ns'");
        verifyFails("<root xmlns:a='u' xmlns:b='u' a:x='1' b:x='2'/>", "Duplicate attributes \"a:x\"");
        verifyFails("<root xmlns:a='u' xmlns:a='v'/>", "Duplicate namespace declaration for prefix 'a'");
        verifyFails("<root xmlns:xml='u'/>", "can not re-bind prefix 'xml'");
        verifyFails("<root xmlns:xmlns='u'/>", "can not re-bind prefix 'xmlns'");
        verifyFails("<root xmlns:a='http://www.w3.org/XML/1998/namespace'/>", "to prefix other than 'xml'");
        verifyFails("<root xmlns='<'/>", "'<' not allowed in attribute value");
        // end of the message depends on how input is split
        verifyFails("<root xmlns='&general;'/>", "Unexpanded ENTITY_REFERENCE (general)");
        verifyFails("<root xmlns:p='&general;'/>", "Unexpanded ENTITY_REFERENCE (general)");
    }

    @Test
    public void testEndElement() throws Exception
    {
        for (String xml : new String[] { "<root></roo>", "<root>a</rood>", "<root><leaf></root>",
                "<rootrootroot></rootrooxroot>", "<rootrootroot></rootrootroox>" }) {
            verifyFails(xml, "Unexpected end tag: expected </");
        }
        verifyFails("<root></roots>", "expected space or closing '>'");
        verifyFails("<root></root x>", "expected space or closing '>'");
        verifyFails("<root/></root>", "Unexpected end element in epilog");
        verifyFails("</root>", "Unexpected end element in prolog");
    }

    @Test
    public void testCharacterEntities() throws Exception
    {
        for (String[] doc : new String[][] {
            { "<root>", "</root>" }, { "<root>a", "</root>" },
            { "<root a='", "'/>" }, { "<root xmlns='", "'/>" }, { "<root xmlns:p='u", "'/>" } })
        {
            verifyFails(doc[0]+"&#x110000;"+doc[1], ENTITY_TOO_BIG);
            verifyFails(doc[0]+"&#1114112;"+doc[1], ENTITY_TOO_BIG);
            verifyFails(doc[0]+"&#xFFFFFFFFFF;"+doc[1], ENTITY_TOO_BIG);
            verifyFails(doc[0]+"&#99999999999;"+doc[1], ENTITY_TOO_BIG);
            verifyFails(doc[0]+"&#12a;"+doc[1], ENTITY_NOT_DEC);
            verifyFails(doc[0]+"&#a;"+doc[1], ENTITY_NOT_DEC);
            verifyFails(doc[0]+"&#x1g;"+doc[1], ENTITY_NOT_HEX);
            verifyFails(doc[0]+"&#xg;"+doc[1], ENTITY_NOT_HEX);
            // Skipping of text does not verify value, if entity is split
            Set<Mode> modes = doc[0].equals("<root>a") ? READING : ALL_MODES;
            verifyFails(modes, doc[0]+"&#0;"+doc[1], "Invalid null character");
            verifyFails(modes, doc[0]+"&#x0;"+doc[1], "Invalid null character");
            verifyFails(modes, doc[0]+"&#xD800;"+doc[1], "Invalid xml content character (0xd800)");
            verifyFails(modes, doc[0]+"&#xFFFE;"+doc[1], "Invalid xml content character (0xfffe)");
            verifyFails(doc[0]+"& "+doc[1], NOT_NAME_START);
            verifyFails(doc[0]+"&amp "+doc[1], "expected ';' following entity name (\"amp\")");
        }
    }

    @Test
    public void testInvalidCharacters() throws Exception
    {
        for (String xml : new String[] { "<root>%</root>", "<root>a%</root>", "<root a='%'/>", "<root xmlns='%'/>",
                "<root %/>", "<root></root%>", "<root/>%", "<!--%--><root/>", "<!--a%--><root/>", "<?a %?><root/>",
                "<root><![CDATA[%]]></root>", "<root><![CDATA[]]>%</root>", "<!DOCTYPE root SYSTEM 'a' [%]><root/>" }) {
            verifyFails(xml.replace('%', '\u0001'), "CTRL-CHAR, code 1");
        }
        for (String xml : new String[] { "<root>%</root>", "<root>a%</root>", "<root a='%'/>", "<root xmlns='%'/>",
                "<!--%--><root/>", "<?a %?><root/>", "<root><![CDATA[%]]></root>" }) {
            verifyFails(xml.replace('%', '\uFFFE'), "0xfffe");
        }
    }

    @Test
    public void testInvalidUtf8() throws Exception
    {
        for (String xml : new String[] { "<root>%</root>", "<root>a%</root>", "<root a='%'/>", "<root xmlns='%'/>",
                "<!--%--><root/>", "<?a %?><root/>", "<root><![CDATA[%]]></root>",
                "<!DOCTYPE root SYSTEM 'a' [%]><root/>" }) {
            // Never valid as the first byte
            verifyFails(withBytes(xml, "\u00FF"), "Illegal XML character");
            verifyFails(withBytes(xml, "\u0080"), "Illegal XML character");
            // Invalid second, third and fourth byte
            verifyFails(withBytes(xml, "\u00C3abc"), "Invalid UTF-8 middle byte 0x61");
            verifyFails(withBytes(xml, "\u00E4abc"), "Invalid UTF-8 middle byte 0x61");
            verifyFails(withBytes(xml, "\u00E4\u0095ab"), "Invalid UTF-8 middle byte 0x61");
            verifyFails(withBytes(xml, "\u00F0abc"), "Invalid UTF-8 middle byte 0x61");
            verifyFails(withBytes(xml, "\u00F0\u009Fab"), "Invalid UTF-8 middle byte 0x61");
            verifyFails(withBytes(xml, "\u00F0\u009F\u0098a"), "Invalid UTF-8 middle byte 0x61");
        }
    }

    // Overlong sequences, and ones for values above 0x10FFFF
    @Test
    public void testOutOfRangeUtf8InAttributes() throws Exception
    {
        for (String template : new String[] { "<root a='x%yz'>text</root>", "<root xmlns='x%yz'>text</root>" }) {
            for (String bytes : new String[] {
                    "\u00F0\u0080\u0080\u0080", // 0x0
                    "\u00F0\u0080\u0080\u00BC", // '<'
                    "\u00F0\u008F\u00BF\u00BD", // 0xFFFD
                    "\u00F4\u0090\u0080\u0080" // 0x110000
            }) {
                final byte[] xml = withBytes(template, bytes);
                // Not (yet) verified unless split between chunks
                final int start = template.indexOf('%');
                for (boolean useBuffer : new boolean[] { false, true }) {
                    for (int split = start+1; split < start+4; ++split) {
                        AsyncXMLStreamReader<?> sr = createReader(useBuffer, Mode.READ);
                        feed(sr, xml, 0, split);
                        assertTokenType(START_DOCUMENT, sr.next());
                        assertTokenType(AsyncXMLStreamReader.EVENT_INCOMPLETE, sr.next());
                        feed(sr, xml, split, xml.length - split);
                        XMLStreamException e = assertThrows(XMLStreamException.class, () -> sr.next());
                        verifyException(e, "Invalid 4-byte UTF-8 sequence");
                    }
                }
            }
            // but lowest, highest valid values fine
            for (String value : new String[] { "\uD800\uDC00", "\uDBFF\uDFFD" }) {
                String exp = template.startsWith("<root a") ? "<root a=\"x"+value+"yz\">"
                        : "<{x"+value+"yz}root xmlns=\"x"+value+"yz\">";
                verifyEvents(template.replace("%", value), exp+"T[text]</root>", exp+"T[]</root>");
            }
        }
    }

    // [aalto-xml#158]
    @Test
    public void testInvalidUtf8InSystemId() throws Exception
    {
        final String xml = "<!DOCTYPE root SYSTEM 'a%'><root/>";
        verifyFails(withBytes(xml, "\u00FF"), "Illegal XML character");
        verifyFails(withBytes(xml, "\u00C3b"), "Invalid UTF-8 middle byte 0x62");
        verifyFails(withBytes(xml, "\u00E4\u0095"), "Invalid UTF-8 middle byte 0x27"); // quote
        verifyFails(withBytes(xml, "\u00EF\u00BF\u00BE"), "Illegal XML character"); // 0xFFFE
        verifyFails(withBytes(xml, "\u00ED\u00A0\u0080"), "Illegal XML character"); // 0xD800
        verifyFails(withBytes(xml, "\u00F0\u0080\u0080\u00BC"), "Invalid 4-byte UTF-8 sequence");
        verifyFails(withBytes(xml, "\u00F4\u0090\u0080\u0080"), "Invalid 4-byte UTF-8 sequence");
        verifyFails(withBytes("<?xml version='1.0' encoding='US-ASCII'?>"+xml, "\u00E9"), "Illegal XML character");
    }

    // Only (some) ASCII characters allowed
    @Test
    public void testInvalidCharsInPublicId() throws Exception
    {
        for (String c : new String[] { "\u00E9", "\u4567", "\uD83D\uDE00", "\t", "<" }) {
            verifyFails("<!DOCTYPE root PUBLIC 'a"+c+"' 's'><root/>", "not valid in PUBLIC ID");
        }
        verifyFails("<!DOCTYPE root PUBLIC 'a\u0001' 's'><root/>", "Illegal character");
    }

    // [aalto-xml#158]
    @Test
    public void testControlCharsInSystemId() throws Exception
    {
        verifyFails("<!DOCTYPE root SYSTEM 'a\u0001b'><root/>", "Illegal XML character");
        verifyFails("<!DOCTYPE root PUBLIC 'pub' '\u001F'><root/>", "Illegal XML character");
        verifyFails("<!DOCTYPE root SYSTEM 'a\u0000'><root/>", "Illegal character (NULL");
    }

    // Replaces '%' with given bytes, each expressed as a character
    private static byte[] withBytes(String xml, String bytes) {
        return xml.replace("%", bytes).getBytes(StandardCharsets.ISO_8859_1);
    }

    @Test
    public void testCommentsAndCData() throws Exception
    {
        verifyFails("<root><!a></root>", "expected either '-' for COMMENT or '[CDATA[' for CDATA section");
        verifyFails("<root><!-a></root>", "expected '-' for COMMENT");
        verifyFails("<!x><root/>", "expected '-' for COMMENT");
        verifyFails("<!-x--><root/>", "expected '-' for COMMENT");
        for (String xml : new String[] { "<root>%</root>", "%<root/>", "<root/>%" }) {
            verifyFails(xml.replace("%", "<!--a--b-->"), "String '--' not allowed in comment");
            verifyFails(xml.replace("%", "<!--a--->"), "String '--' not allowed in comment");
        }
        verifyFails("<root><![xDATA[]]></root>", "expected 'C' for CDATA");
        verifyFails("<root><![CxATA[]]></root>", "expected 'D' for CDATA");
        verifyFails("<root><![CDxTA[]]></root>", "expected 'A' for CDATA");
        verifyFails("<root><![CDAxA[]]></root>", "expected 'T' for CDATA");
        verifyFails("<root><![CDATx[]]></root>", "expected 'A' for CDATA");
        verifyFails("<root><![CDATA ]]></root>", "expected '[' for CDATA");
    }

    @Test
    public void testProcessingInstructions() throws Exception
    {
        for (String xml : new String[] { "<root>%</root>", "<!-- -->%<root/>", "<root/>%" }) {
            verifyFails(xml.replace("%", "<?xml version='1.0'?>"), "Illegal processing instruction target");
            verifyFails(xml.replace("%", "<?XmL?>"), "Illegal processing instruction target");
            verifyFails(xml.replace("%", "<??>"), NOT_NAME_START);
            verifyFails(xml.replace("%", "<?a?b?>"), "expected either white space, or closing '?>'");
            verifyFails(xml.replace("%", "<?a<?>"), "expected either white space, or closing '?>'");
        }
    }

    @Test
    public void testContentOutsideRoot() throws Exception
    {
        verifyFails("text<root/>", "Unexpected character 't' (code 116) in prolog");
        verifyFails("<root/>text", "Unexpected character 't' (code 116) in epilog");
        verifyFails("<root/><root/>", "Second root element");
        verifyFails("<root/><!DOCTYPE root>", "Unexpected character 'D' (code 68) in epilog");
    }

    @Test
    public void testDoctype() throws Exception
    {
        verifyFails("<!DOCTYPE root><!DOCTYPE root><root/>", "Duplicate DOCTYPE declaration");
        verifyFails("<!doctype root><root/>", "expected '-' for COMMENT");
        verifyFails("<!DOCTYPES root><root/>", "expected 'DOCTYPE'");
        verifyFails("<!DOCTYPE><root/>", "expected space after 'DOCTYPE'");
        verifyFails("<!DOCTYPE root/><root/>", "expected space after root name");
        verifyFails("<!DOCTYPE root SYSTEMS 'a'><root/>", "expected either PUBLIC or SYSTEM");
        verifyFails("<!DOCTYPE root OTHER 'a'><root/>", "expected either PUBLIC or SYSTEM");
        verifyFails("<!DOCTYPE root SYSTEM><root/>", "expected space after SYSTEM keyword");
        verifyFails("<!DOCTYPE root SYSTEM a><root/>", "for SYSTEM ID");
        verifyFails("<!DOCTYPE root PUBLIC><root/>", "expected space after PUBLIC keyword");
        verifyFails("<!DOCTYPE root PUBLIC a><root/>", "for PUBLIC ID");
        verifyFails("<!DOCTYPE root PUBLIC 'a'><root/>", "expected space after PUBLIC ID");
        verifyFails("<!DOCTYPE root PUBLIC 'a' b><root/>", "for SYSTEM ID");
        verifyFails("<!DOCTYPE root PUBLIC '\u00E9' 'b'><root/>", "not valid in PUBLIC ID");
        verifyFails("<!DOCTYPE root SYSTEM 'b' x><root/>", "expected either '[' for internal subset, or '>'");
        verifyFails("<!DOCTYPE root SYSTEM 'b' []x><root/>", "expected '>' to end DTD");
    }

    @Test
    public void testXmlDeclaration() throws Exception
    {
        verifyFails("<?xml encoding='UTF-8'?><root/>", "Unexpected keyword 'encoding'");
        verifyFails("<?xml versions='1.0'?><root/>", "Unexpected keyword 'versions'");
        verifyFails("<?xml version '1.0'?><root/>", "expected '=' after 'version'");
        verifyFails("<?xml version=1.0?><root/>", "in xml declaration for version value");
        verifyFails("<?xml version=''?><root/>", "Unrecognized XML version ''");
        verifyFails("<?xml version='1.2'?><root/>", "Unrecognized XML version '1.2'");

        verifyFails("<?xml version='1.0'encoding='UTF-8'?><root/>", "expected space after version value");
        verifyFails("<?xml version='1.0' encodin='UTF-8'?><root/>", "Unexpected keyword 'encodin'");
        verifyFails("<?xml version='1.0' encoding 'UTF-8'?><root/>", "expected '=' after 'encoding'");
        verifyFails("<?xml version='1.0' encoding=UTF-8?><root/>", "in xml declaration for encoding value");
        verifyFails("<?xml version='1.0' encoding='UTF-16'?><root/>", "Unsupported encoding 'UTF-16'");

        verifyFails("<?xml version='1.0' encoding='UTF-8'standalone='yes'?><root/>", "expected space after encoding value");
        // actual keyword reported depends on how input is split
        verifyFails("<?xml version='1.0' encoding='UTF-8' other='yes'?><root/>", "expected 'standalone'");
        verifyFails("<?xml version='1.0' standalone 'yes'?><root/>", "expected '=' after 'standalone'");
        verifyFails("<?xml version='1.0' standalone=yes?><root/>", "in xml declaration for standalone value");
        verifyFails("<?xml version='1.0' standalone='maybe'?><root/>", "Invalid standalone value 'maybe'");

        verifyFails("<?xml version='1.0' standalone='yes' x?><root/>", "expected '?>' to end xml declaration");
        verifyFails("<?xml version='1.0'?x><root/>", "expected '>' to end xml declaration");
    }
}

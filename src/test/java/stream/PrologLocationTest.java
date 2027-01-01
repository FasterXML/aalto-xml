package stream;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.codehaus.stax2.XMLStreamReader2;
import org.codehaus.stax2.io.Stax2ByteArraySource;
import org.codehaus.stax2.io.Stax2CharArraySource;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for locations blocking parser reports for events in prolog and epilog.
 */
public class PrologLocationTest extends base.BaseTestCase
{
    // White space between events is not part of either
    @Test
    public void testEventLocations() throws Exception
    {
        verifyLocations("<?xml version='1.0'?>\n\n  <!--a\n-->\n <?p x?>\n<!DOCTYPE root>\n  <root>\n</root>\n <!--e-->\n",
                "5@3:3:25 3@5:2:36 11@6:1:44 1@7:3:62 4@7:9:68 2@8:1:69 5@9:2:78 end@10:1:87 ");
        verifyLocations("<?xml version='1.0'?><root/>", "1@1:22:21 2@1:22:21 end@1:29:28 ");
    }

    @Test
    public void testEventLocationsWithoutXmlDeclaration() throws Exception
    {
        verifyLocations("\n\n  <!--a\n-->\n <?p x?>\n<!DOCTYPE root>\n  <root>\n</root>\n <!--e-->\n",
                "5@3:3:4 3@5:2:15 11@6:1:23 1@7:3:41 4@7:9:47 2@8:1:48 5@9:2:57 end@10:1:66 ");
        verifyLocations("<root/>", "1@1:1:0 2@1:1:0 end@1:8:7 ");
        verifyLocations("\r\n <root/>\r", "1@2:2:3 2@2:2:3 end@3:1:11 ");
        verifyLocations("<!--a-->\r<root/>", "5@1:1:0 1@2:1:9 2@2:1:9 end@2:8:16 ");
    }

    @Test
    public void testLinefeedsInDoctypeIds() throws Exception
    {
        verifyLocations("<!DOCTYPE root PUBLIC 'a\nb\n\nc' 's\ny'><root/>",
                "11@1:1:0 1@5:4:37 2@5:4:37 end@5:11:44 ");
        verifyLocations("<!DOCTYPE root PUBLIC '\ra\r\n' '\r\ns'><root/>",
                "11@1:1:0 1@4:4:35 2@4:4:35 end@4:11:42 ");
    }

    // Declaration is handled separately, before the rest of document
    @Test
    public void testLinefeedsInXmlDeclaration() throws Exception
    {
        verifyLocations("<?xml\nversion='1.0'\r\n\rstandalone='yes'\n ?><root/>\n<!--a-->",
                "1@5:4:42 2@5:4:42 5@6:1:50 end@6:9:58 ");
    }

    // Encodings other than UTF-8 decoded separately: offsets in characters, not bytes
    @Test
    public void testXmlDeclarationWithOtherEncodings() throws Exception
    {
        for (String enc : new String[] { "ISO-8859-2", "UTF-16BE", "UTF-16LE", "UTF-32BE" }) {
            final String decl = "<?xml version='1.0'\n encoding='"+enc+"'\n ?>";
            final byte[] doc = (decl+"<root/>\n<!--a-->").getBytes(enc);
            final int off = decl.length();
            final String exp = "1@3:4:"+off+" 2@3:4:"+off+" 5@4:1:"+(off+8)+" end@4:9:"+(off+16)+" ";
            assertEquals(exp, locations(newInputFactory().createXMLStreamReader(new ByteArrayInputStream(doc))), enc);
            assertEquals(exp, locations(newInputFactory().createXMLStreamReader(oneByteAtATime(doc))), enc);
        }
    }

    @Test
    public void testEmptySlices() throws Exception
    {
        verifyEmpty(newInputFactory().createXMLStreamReader(new Stax2ByteArraySource(new byte[8], 5, 0)));
        verifyEmpty(newInputFactory().createXMLStreamReader(new Stax2CharArraySource(new char[8], 5, 0)));
    }

    private void verifyEmpty(XMLStreamReader sr) throws Exception
    {
        try {
            sr.next();
            fail("Should not pass");
        } catch (XMLStreamException e) {
            verifyException(e, "Unexpected End-of-input in prolog");
            assertEquals("1:1:0 ", locationDesc(e.getLocation()));
        }
    }

    @Test
    public void testTruncatedXmlDeclaration() throws Exception
    {
        // ends in the middle of the last character
        final byte[] doc = Arrays.copyOf("<?xml version='1.0' ".getBytes("UTF-16BE"), 39);
        try {
            newInputFactory().createXMLStreamReader(new ByteArrayInputStream(doc));
            fail("Should not pass");
        } catch (XMLStreamException e) {
            verifyException(e, "Unexpected end-of-input in xml declaration");
        }
    }

    // Byte order mark included in offset, but not in column
    @Test
    public void testByteOrderMark() throws Exception
    {
        for (String decl : new String[] { "", "<?xml version='1.0'?>" }) {
            final String xml = "\uFEFF"+decl+"<root/>";
            final int len = decl.length();
            assertEquals("1@1:"+(len+1)+":"+(len+3)+" 2@1:"+(len+1)+":"+(len+3)+" end@1:"+(len+8)+":"+(len+10)+" ",
                    locations(newInputFactory().createXMLStreamReader(
                            new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)))), xml);
            assertEquals("1@1:"+(len+1)+":"+(len+1)+" 2@1:"+(len+1)+":"+(len+1)+" end@1:"+(len+8)+":"+(len+8)+" ",
                    locations(newInputFactory().createXMLStreamReader(new StringReader(xml))), xml);
        }
    }

    private void verifyLocations(String xml, String exp) throws Exception
    {
        final byte[] utf8 = xml.getBytes(StandardCharsets.UTF_8);
        assertEquals(exp, locations(newInputFactory().createXMLStreamReader(new ByteArrayInputStream(utf8))), xml);
        assertEquals(exp, locations(newInputFactory().createXMLStreamReader(new StringReader(xml))), xml);

        // Slices of bigger arrays
        assertEquals(exp, locations(newInputFactory().createXMLStreamReader(
                new Stax2ByteArraySource(("<x>\n"+xml+" ").getBytes(StandardCharsets.UTF_8), 4, utf8.length))), xml);
        assertEquals(exp, locations(newInputFactory().createXMLStreamReader(
                new Stax2CharArraySource(("<x>\n"+xml+" ").toCharArray(), 4, xml.length()))), xml);

        // And then with input buffer ending at every position
        assertEquals(exp, locations(newInputFactory().createXMLStreamReader(oneByteAtATime(utf8))), xml);
        assertEquals(exp, locations(newInputFactory().createXMLStreamReader(new StringReader(xml) {
            @Override
            public int read(char[] b, int off, int len) throws IOException {
                return super.read(b, off, Math.min(1, len));
            }
        })), xml);
    }

    private static String locations(XMLStreamReader sr) throws XMLStreamException
    {
        final StringBuilder sb = new StringBuilder();
        int type;
        while ((type = sr.next()) != END_DOCUMENT) {
            sb.append(type).append('@').append(locationDesc(sr.getLocation()));
        }
        return sb.append("end@").append(locationDesc(((XMLStreamReader2) sr).getLocationInfo().getCurrentLocation()))
                .toString();
    }

    private static InputStream oneByteAtATime(byte[] data) {
        return new ByteArrayInputStream(data) {
            @Override
            public synchronized int read(byte[] b, int off, int len) {
                return super.read(b, off, Math.min(1, len));
            }
        };
    }
}

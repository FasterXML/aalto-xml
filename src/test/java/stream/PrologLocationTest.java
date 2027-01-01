package stream;

import java.io.*;
import java.nio.charset.StandardCharsets;

import javax.xml.stream.Location;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.codehaus.stax2.XMLStreamReader2;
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

    private void verifyLocations(String xml, String exp) throws Exception
    {
        final byte[] utf8 = xml.getBytes(StandardCharsets.UTF_8);
        assertEquals(exp, locations(newInputFactory().createXMLStreamReader(new ByteArrayInputStream(utf8))), xml);
        assertEquals(exp, locations(newInputFactory().createXMLStreamReader(new StringReader(xml))), xml);

        // And then with input buffer ending at every position. But not within XML declaration:
        // offset would not include the part of declaration in preceding buffers
        if (xml.startsWith("<?xml")) {
            return;
        }
        assertEquals(exp, locations(newInputFactory().createXMLStreamReader(new ByteArrayInputStream(utf8) {
            @Override
            public synchronized int read(byte[] b, int off, int len) {
                return super.read(b, off, Math.min(1, len));
            }
        })), xml);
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
            append(sb.append(type), sr.getLocation());
        }
        append(sb.append("end"), ((XMLStreamReader2) sr).getLocationInfo().getCurrentLocation());
        return sb.toString();
    }

    private static void append(StringBuilder sb, Location loc) {
        sb.append('@').append(loc.getLineNumber()).append(':').append(loc.getColumnNumber())
            .append(':').append(loc.getCharacterOffset()).append(' ');
    }
}

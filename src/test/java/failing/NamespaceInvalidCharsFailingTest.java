package failing;

import java.io.ByteArrayInputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;

import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Reproducers for [aalto-xml#160]: blocking parsers accept invalid characters in
 * namespace URIs.
 */
public class NamespaceInvalidCharsFailingTest extends base.BaseTestCase
{
    @Test
    public void testUnpairedSurrogateFromReader() throws Exception {
        _verifyFails('\uD83D', false);
    }

    @Test
    public void testNonCharacterFromReader() throws Exception {
        _verifyFails('\uFFFE', false);
    }

    @Test
    public void testNonCharacterFromBytes() throws Exception {
        _verifyFails('\uFFFE', true);
    }

    private void _verifyFails(char invalid, boolean useBytes) throws Exception
    {
        // Other attributes ("attr") for comparison: these are handled correctly
        for (String name : new String[] { "attr", "xmlns", "xmlns:ns" }) {
            final String xml = "<root "+name+"='a"+invalid+"b'/>";
            final XMLStreamReader sr = useBytes
                    ? newInputFactory().createXMLStreamReader(
                            new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)))
                    : newInputFactory().createXMLStreamReader(new StringReader(xml));
            assertThrows(XMLStreamException.class, () -> sr.next(), "Attribute: "+name);
        }
    }
}

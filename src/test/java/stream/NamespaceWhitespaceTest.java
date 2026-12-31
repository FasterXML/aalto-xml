package stream;

import java.io.ByteArrayInputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;

import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.junit.jupiter.api.Test;

import com.fasterxml.aalto.stax.InputFactoryImpl;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * White space in namespace declarations is to be normalized the same way
 * as in values of other attributes.
 */
public class NamespaceWhitespaceTest extends base.BaseTestCase
{
    @Test
    public void testWhitespaceNormalization() throws Exception
    {
        _verify("a\tb", "a b");
        _verify("a\nb", "a b");
        _verify("a\rb", "a b");
        _verify("a\r\nb", "a b");
        _verify("\r\n\r\r\n\n", "    ");
        // but not if expressed as character entities
        _verify("&#9;&#10;&#13;", "\t\n\r");
    }

    private void _verify(String value, String exp) throws Exception
    {
        final String xml = "<root xmlns='"+value+"' xmlns:ns='"+value+"' attr='"+value+"'/>";
        _verify(new InputFactoryImpl().createXMLStreamReader(new StringReader(xml)), exp);
        _verify(new InputFactoryImpl().createXMLStreamReader(
                new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))), exp);
    }

    private void _verify(XMLStreamReader sr, String exp) throws XMLStreamException
    {
        assertTokenType(START_ELEMENT, sr.next());
        assertEquals(exp, sr.getNamespaceURI());
        assertEquals(exp, sr.getNamespaceURI("ns"));
        assertEquals(exp, sr.getAttributeValue(0));
        sr.close();
    }
}

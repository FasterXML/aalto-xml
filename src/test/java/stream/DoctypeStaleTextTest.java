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
 * DOCTYPE without internal subset must not expose text of the preceding event.
 */
public class DoctypeStaleTextTest extends base.BaseTestCase
{
    private final static String XML = "<!--abc--><!DOCTYPE root><root/>";

    @Test
    public void testWithBytes() throws Exception {
        _verify(new InputFactoryImpl().createXMLStreamReader(
                new ByteArrayInputStream(XML.getBytes(StandardCharsets.UTF_8))));
    }

    @Test
    public void testWithReader() throws Exception {
        _verify(new InputFactoryImpl().createXMLStreamReader(new StringReader(XML)));
    }

    private void _verify(XMLStreamReader sr) throws XMLStreamException
    {
        assertTokenType(COMMENT, sr.next());
        assertEquals("abc", sr.getText());
        assertTokenType(DTD, sr.next());
        assertEquals("", sr.getText());
        assertTokenType(START_ELEMENT, sr.next());
        sr.close();
    }
}

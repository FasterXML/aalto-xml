package stax2.vwstream;

import java.io.ByteArrayOutputStream;

import javax.xml.stream.XMLStreamException;

import org.codehaus.stax2.XMLStreamWriter2;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests to verify that stream writer and validator agree on which elements
 * are open, even if closing of an element fails [aalto-xml#172]
 */
public class TestValidationAfterFailure
    extends BaseOutputTest
{
    private final static String DTD =
            "<!ELEMENT root (leaf,last)>\n"
            +"<!ELEMENT leaf (#PCDATA)>\n"
            +"<!ELEMENT last EMPTY>\n";

    private final static String DTD_REQUIRED_ATTR = DTD
            +"<!ATTLIST leaf a CDATA #REQUIRED>\n";

    private final ByteArrayOutputStream _bytes = new ByteArrayOutputStream();

    @Test
    public void testFailedOutputOfEmptyElement() throws Exception
    {
        XMLStreamWriter2 w = _writer(DTD);
        w.writeStartElement("root");
        w.writeEmptyElement("leaf");
        w.writeRaw("\uD83D", false);
        verifyException(assertThrows(XMLStreamException.class,
                () -> w.writeEmptyElement("last")), "surrogate");
        _finish(w, "<root><leaf<last/></root>");
    }

    @Test
    public void testFailedOutputOfStartElementWithoutContent() throws Exception
    {
        XMLStreamWriter2 w = _writer(DTD);
        w.writeStartElement("root");
        w.writeStartElement("leaf");
        w.writeRaw("\uD83D", false);
        verifyException(assertThrows(XMLStreamException.class, w::writeEndElement), "surrogate");
        _finish(w, "<root><leaf<last/></root>");
    }

    @Test
    public void testFailedOutputOfEndElement() throws Exception
    {
        XMLStreamWriter2 w = _writer(DTD);
        w.writeStartElement("root");
        w.writeStartElement("leaf");
        w.writeCharacters("x\uD83D");
        verifyException(assertThrows(XMLStreamException.class, w::writeEndElement), "surrogate");
        _finish(w, "<root><leaf>x<last/></root>");
    }

    @Test
    public void testFailedValidationOfEmptyElement() throws Exception
    {
        XMLStreamWriter2 w = _writer(DTD_REQUIRED_ATTR);
        w.writeStartElement("root");
        w.writeEmptyElement("leaf");
        verifyException(assertThrows(XMLStreamException.class,
                () -> w.writeEmptyElement("last")), "required attribute");
        _finish(w, "<root><leaf<last/></root>");
    }

    @Test
    public void testFailedValidationOfStartElementWithoutContent() throws Exception
    {
        XMLStreamWriter2 w = _writer(DTD_REQUIRED_ATTR);
        w.writeStartElement("root");
        w.writeStartElement("leaf");
        verifyException(assertThrows(XMLStreamException.class, w::writeEndElement), "required attribute");
        _finish(w, "<root><leaf<last/></root>");
    }

    // Only valid if validator knows that "leaf" has been closed
    private void _finish(XMLStreamWriter2 w, String exp) throws Exception
    {
        w.writeEmptyElement("last");
        w.writeEndElement();
        w.close();
        assertEquals(exp, _bytes.toString("UTF-8"));
    }

    // Byte-based output needed, as only that keeps track of surrogates
    private XMLStreamWriter2 _writer(String dtd) throws XMLStreamException
    {
        XMLStreamWriter2 w = (XMLStreamWriter2)
                getOutputFactory().createXMLStreamWriter(_bytes, "UTF-8");
        w.validateAgainst(parseDTDSchema(dtd));
        return w;
    }
}

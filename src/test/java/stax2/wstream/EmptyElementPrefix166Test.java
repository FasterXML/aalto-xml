package stax2.wstream;

import java.io.StringWriter;

import javax.xml.stream.*;

import org.codehaus.stax2.XMLStreamReader2;
import org.codehaus.stax2.XMLStreamWriter2;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for [aalto-xml#166]: namespace declarations of an element written using
 * <code>writeEmptyElement()</code> must not be used for elements that follow it.
 */
public class EmptyElementPrefix166Test extends BaseWriterTest
{
    private final static String NS = "urn:x";

    @Test
    public void testRepairing() throws Exception
    {
        for (String prefix : new String[] { "p", "" }) {
            for (boolean empty : new boolean[] { true, false }) {
                StringWriter strw = new StringWriter();
                XMLStreamWriter2 w = getRepairingWriter(strw);
                w.writeStartElement("root");
                w.writeEmptyElement(prefix, "a", NS);
                _writeElement(w, empty);
                w.writeEndElement();
                w.close();

                String first = prefix.isEmpty() ? "<a xmlns=\"urn:x\"/>" : "<p:a xmlns:p=\"urn:x\"/>";
                String xml = strw.toString();
                assertTrue(xml.startsWith("<root>" + first + "<"), xml);
                _verifySecond(xml);
            }
        }
    }

    @Test
    public void testNonRepairingUnbound() throws Exception
    {
        for (String prefix : new String[] { "p", "" }) {
            for (boolean empty : new boolean[] { true, false }) {
                StringWriter strw = new StringWriter();
                XMLStreamWriter2 w = getNonRepairingWriter(strw, true);
                w.writeStartElement("root");
                w.writeEmptyElement(prefix, "a", NS);
                w.writeNamespace(prefix, NS);
                verifyException(assertThrows(XMLStreamException.class, () -> _writeElement(w, empty)),
                        "Unbound namespace URI 'urn:x'");
            }
        }
    }

    // Bindings of parent are to be used, even if sibling has other ones
    @Test
    public void testNonRepairingBoundByParent() throws Exception
    {
        StringWriter strw = new StringWriter();
        XMLStreamWriter2 w = getNonRepairingWriter(strw, true);
        w.writeStartElement("root");
        w.writeNamespace("q", NS);
        w.writeEmptyElement("p", "a", NS);
        w.writeNamespace("p", NS);
        w.writeEmptyElement(NS, "b");
        w.writeStartElement(NS, "c");
        w.writeEndElement();
        w.writeEndElement();
        w.close();
        assertEquals("<root xmlns:q=\"urn:x\"><p:a xmlns:p=\"urn:x\"/><q:b/><q:c/></root>",
                strw.toString());
    }

    // Prefixes may be bound before writing the element that declares them, which
    // is when preceding empty element has not yet been closed
    @Test
    public void testNonRepairingSetPrefixAfterEmpty() throws Exception
    {
        for (String prefix : new String[] { "p", "" }) {
            for (boolean empty : new boolean[] { true, false }) {
                StringWriter strw = new StringWriter();
                XMLStreamWriter2 w = getNonRepairingWriter(strw, true);
                w.writeStartElement("root");
                w.writeEmptyElement("a");
                w.writeNamespace("z", "urn:z");
                w.setPrefix(prefix, NS);
                if (empty) {
                    w.writeEmptyElement(NS, "b");
                } else {
                    w.writeStartElement(NS, "b");
                }
                w.writeNamespace(prefix, NS);
                if (!empty) {
                    w.writeEndElement();
                }
                // Declaration of the first one still not visible
                verifyException(assertThrows(XMLStreamException.class,
                        () -> w.writeEmptyElement("urn:z", "c")), "Unbound namespace URI 'urn:z'");
                w.writeEndElement();
                w.close();
                String b = prefix.isEmpty() ? "<b xmlns=\"urn:x\"/>" : "<p:b xmlns:p=\"urn:x\"/>";
                assertEquals("<root><a xmlns:z=\"urn:z\"/>" + b + "</root>", strw.toString());
            }
        }
    }

    // Prefix set for empty element must also work for its own attributes
    @Test
    public void testNonRepairingSetPrefixForAttribute() throws Exception
    {
        StringWriter strw = new StringWriter();
        XMLStreamWriter2 w = getNonRepairingWriter(strw, true);
        w.writeStartElement("root");
        w.writeEmptyElement("a");
        w.setPrefix("p", NS);
        w.writeNamespace("p", NS);
        w.writeAttribute(NS, "attr", "1");
        w.writeEndElement();
        w.close();
        assertEquals("<root><a xmlns:p=\"urn:x\" p:attr=\"1\"/></root>", strw.toString());
    }

    // Binding set and declared for empty element itself is not for the following ones
    @Test
    public void testNonRepairingSetPrefixDeclaredByEmpty() throws Exception
    {
        for (String prefix : new String[] { "p", "" }) {
            for (boolean text : new boolean[] { true, false }) {
                XMLStreamWriter2 w = getNonRepairingWriter(new StringWriter(), true);
                w.writeStartElement("root");
                w.writeEmptyElement("a");
                w.setPrefix(prefix, NS);
                w.writeNamespace(prefix, NS);
                if (text) {
                    w.writeCharacters("text");
                }
                verifyException(assertThrows(XMLStreamException.class,
                        () -> w.writeStartElement(NS, "b")), "Unbound namespace URI 'urn:x'");
            }
        }
    }

    // ... and must not replace binding of the parent
    @Test
    public void testNonRepairingParentBindingRetained() throws Exception
    {
        for (String prefix : new String[] { "p", "" }) {
            StringWriter strw = new StringWriter();
            XMLStreamWriter2 w = getNonRepairingWriter(strw, true);
            w.writeStartElement(prefix, "root", "urn:1");
            w.writeNamespace(prefix, "urn:1");
            w.writeEmptyElement(prefix, "a", "urn:2");
            w.setPrefix(prefix, "urn:2");
            w.writeNamespace(prefix, "urn:2");
            w.writeEmptyElement("urn:1", "b");
            w.writeEmptyElement("urn:1", "c");
            w.writeEndElement();
            w.close();
            String xml = strw.toString();
            String p = prefix.isEmpty() ? "" : "p:";
            assertTrue(xml.endsWith("/><" + p + "b/><" + p + "c/></" + p + "root>"), xml);
        }
    }

    // Default namespace of parent can not be used if it is about to be changed
    @Test
    public void testNonRepairingDefaultNsChangedAfterEmpty() throws Exception
    {
        StringWriter strw = new StringWriter();
        XMLStreamWriter2 w = getNonRepairingWriter(strw, true);
        w.writeStartElement("", "root", "urn:1");
        w.writeDefaultNamespace("urn:1");
        w.writeNamespace("q", "urn:1");
        w.writeEmptyElement("a");
        w.setDefaultNamespace("urn:2");
        w.writeEmptyElement("urn:1", "b");
        w.writeDefaultNamespace("urn:2");
        w.writeEndElement();
        w.close();
        assertEquals("<root xmlns=\"urn:1\" xmlns:q=\"urn:1\"><a/><q:b xmlns=\"urn:2\"/></root>",
                strw.toString());

        // and if there is no alternative, must fail
        XMLStreamWriter2 w2 = getNonRepairingWriter(new StringWriter(), true);
        w2.writeStartElement("", "root", "urn:1");
        w2.writeDefaultNamespace("urn:1");
        w2.writeEmptyElement("a");
        w2.setDefaultNamespace("urn:2");
        verifyException(assertThrows(XMLStreamException.class,
                () -> w2.writeStartElement("urn:1", "b")), "Unbound namespace URI 'urn:1'");
    }

    // Default namespace is preferred over prefixes, same as without an empty element
    @Test
    public void testNonRepairingDefaultNsPreferredAfterEmpty() throws Exception
    {
        for (boolean empty : new boolean[] { true, false }) {
            StringWriter strw = new StringWriter();
            XMLStreamWriter2 w = getNonRepairingWriter(strw, true);
            w.writeStartElement("root");
            if (empty) {
                w.writeEmptyElement("a");
            }
            w.setDefaultNamespace(NS);
            w.setPrefix("p", NS);
            w.writeEmptyElement(NS, "b");
            w.writeDefaultNamespace(NS);
            w.writeEndElement();
            w.close();
            assertEquals("<root>" + (empty ? "<a/>" : "") + "<b xmlns=\"urn:x\"/></root>",
                    strw.toString());
        }
    }

    // Binding is only for the element right after the empty one, if any
    @Test
    public void testNonRepairingSetPrefixNotRetained() throws Exception
    {
        XMLStreamWriter2 w = getNonRepairingWriter(new StringWriter(), true);
        w.writeStartElement("root");
        w.writeEmptyElement("a");
        w.setPrefix("p", NS);
        w.writeStartElement("c");
        w.writeEmptyElement("d");
        verifyException(assertThrows(XMLStreamException.class,
                () -> w.writeEmptyElement(NS, "e")), "Unbound namespace URI 'urn:x'");
        w.writeEndElement();
        verifyException(assertThrows(XMLStreamException.class,
                () -> w.writeEmptyElement(NS, "f")), "Unbound namespace URI 'urn:x'");
    }

    @Test
    public void testCopyAfterEmpty() throws Exception
    {
        final String DOC = "<p:b xmlns:p=\"urn:x\" p:attr=\"1\"><c xmlns=\"urn:y\"/></p:b>";
        for (boolean repairing : new boolean[] { true, false }) {
            StringWriter strw = new StringWriter();
            XMLStreamWriter2 w = repairing ? getRepairingWriter(strw) : getNonRepairingWriter(strw, true);
            w.writeStartElement("root");
            w.writeEmptyElement("a");
            XMLStreamReader2 sr = constructNsStreamReader(DOC, true);
            while (sr.next() != XMLStreamConstants.END_DOCUMENT) {
                w.copyEventFromReader(sr, false);
            }
            sr.close();
            w.writeEndElement();
            w.close();
            assertEquals("<root><a/>" + DOC + "</root>", strw.toString());
        }
    }

    private void _writeElement(XMLStreamWriter2 w, boolean empty) throws XMLStreamException
    {
        if (empty) {
            w.writeEmptyElement(NS, "b");
        } else {
            w.writeStartElement(NS, "b");
            w.writeEndElement();
        }
    }

    private void _verifySecond(String xml) throws XMLStreamException
    {
        XMLStreamReader2 sr = constructNsStreamReader(xml, true);
        int count = 0;
        while (sr.next() != XMLStreamConstants.END_DOCUMENT) {
            if (sr.getEventType() == XMLStreamConstants.START_ELEMENT
                    && !sr.getLocalName().equals("root")) {
                assertEquals(NS, sr.getNamespaceURI());
                ++count;
            }
        }
        sr.close();
        assertEquals(2, count);
    }
}

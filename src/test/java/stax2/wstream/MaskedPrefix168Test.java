package stax2.wstream;

import java.io.StringWriter;
import java.time.Duration;
import java.util.*;

import javax.xml.namespace.NamespaceContext;
import javax.xml.namespace.QName;
import javax.xml.stream.*;

import org.codehaus.stax2.XMLStreamReader2;
import org.codehaus.stax2.XMLStreamWriter2;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for [aalto-xml#168]: prefix that has been re-declared for another
 * namespace must not be used for the namespace it was earlier bound to.
 */
public class MaskedPrefix168Test extends BaseWriterTest
{
    @Test
    public void testNonRepairingMasked() throws Exception
    {
        XMLStreamWriter2 w = _startMasked(new StringWriter(), false);
        verifyException(assertThrows(XMLStreamException.class,
                () -> w.writeAttribute("urn:1", "attr", "1")), "Unbound namespace URI 'urn:1'");
        verifyException(assertThrows(XMLStreamException.class,
                () -> w.writeStartElement("urn:1", "d")), "Unbound namespace URI 'urn:1'");
        verifyException(assertThrows(XMLStreamException.class,
                () -> w.writeEmptyElement("urn:1", "d")), "Unbound namespace URI 'urn:1'");
    }

    @Test
    public void testNonRepairingOtherPrefix() throws Exception
    {
        StringWriter strw = new StringWriter();
        XMLStreamWriter2 w = getNonRepairingWriter(strw, true);
        w.writeStartElement("p", "root", "urn:1");
        // one before, one after masked one
        w.writeNamespace("q", "urn:1");
        w.writeNamespace("p", "urn:1");
        w.writeStartElement("p", "c", "urn:2");
        w.writeNamespace("p", "urn:2");
        w.writeAttribute("urn:1", "attr", "1");
        w.writeEmptyElement("urn:1", "d");
        w.writeEmptyElement("urn:2", "e");
        w.writeEndElement();
        // No longer masked
        w.writeEmptyElement("urn:1", "f");
        w.writeEndElement();
        w.close();
        assertEquals("<p:root xmlns:q=\"urn:1\" xmlns:p=\"urn:1\">"
                + "<p:c xmlns:p=\"urn:2\" q:attr=\"1\"><q:d/><p:e/></p:c><p:f/></p:root>",
                strw.toString());
    }

    // Masked by element that is not the closest one with declarations; and then
    // bound back to the original one
    @Test
    public void testNonRepairingNested() throws Exception
    {
        StringWriter strw = new StringWriter();
        XMLStreamWriter2 w = _startMasked(strw, false);
        w.writeStartElement("x");
        w.writeNamespace("z", "urn:z");
        verifyException(assertThrows(XMLStreamException.class,
                () -> w.writeStartElement("urn:1", "d")), "Unbound namespace URI 'urn:1'");
        w.writeStartElement("p", "y", "urn:1");
        w.writeNamespace("p", "urn:1");
        w.writeEmptyElement("urn:1", "d");
        w.writeEmptyElement("urn:z", "e");
        verifyException(assertThrows(XMLStreamException.class,
                () -> w.writeStartElement("urn:2", "f")), "Unbound namespace URI 'urn:2'");
        w.writeEndDocument();
        w.close();
        assertEquals("<p:root xmlns:p=\"urn:1\"><p:c xmlns:p=\"urn:2\"><x xmlns:z=\"urn:z\">"
                + "<p:y xmlns:p=\"urn:1\"><p:d/><z:e/></p:y></x></p:c></p:root>",
                strw.toString());
    }

    @Test
    public void testRepairing() throws Exception
    {
        StringWriter strw = new StringWriter();
        XMLStreamWriter2 w = _startMasked(strw, true);
        w.writeAttribute("urn:1", "attr", "1");
        w.writeStartElement("urn:2", "x");
        w.writeEndElement();
        w.writeEndElement();
        w.writeStartElement("p", "c", "urn:2");
        w.writeEmptyElement("urn:1", "d");
        w.writeEndDocument();
        w.close();

        XMLStreamReader2 sr = constructNsStreamReader(strw.toString(), true);
        List<String> names = new ArrayList<>();
        while (sr.next() != XMLStreamConstants.END_DOCUMENT) {
            if (sr.getEventType() == XMLStreamConstants.START_ELEMENT) {
                names.add(sr.getName().toString());
                for (int i = 0; i < sr.getAttributeCount(); ++i) {
                    names.add("@" + sr.getAttributeName(i));
                }
            }
        }
        sr.close();
        assertEquals(Arrays.asList("{urn:1}root", "{urn:2}c", "@{urn:1}attr", "{urn:2}x",
                "{urn:2}c", "{urn:1}d"), names);
    }

    // Calling setPrefix() counts as re-declaration for the rest of the current element
    @Test
    public void testNonRepairingMaskedBySetPrefix() throws Exception
    {
        XMLStreamWriter2 w = getNonRepairingWriter(new StringWriter(), true);
        w.writeStartElement("p", "root", "urn:1");
        w.writeNamespace("p", "urn:1");
        w.writeStartElement("x");
        w.setPrefix("p", "urn:2");
        w.writeStartElement("urn:2", "c");
        w.writeNamespace("p", "urn:2");
        w.writeEndElement();
        verifyException(assertThrows(XMLStreamException.class,
                () -> w.writeEmptyElement("urn:1", "d")), "Unbound namespace URI 'urn:1'");
        w.writeEndElement();
        w.writeEmptyElement("urn:1", "d");
    }

    // Namespace context is to return empty String, not null, for unbound prefixes
    @Test
    public void testRepairingWithRootContext() throws Exception
    {
        final NamespaceContext ctxt = new NamespaceContext() {
            @Override
            public String getNamespaceURI(String prefix) { return ""; }
            @Override
            public String getPrefix(String uri) { return null; }
            @Override
            public Iterator<String> getPrefixes(String uri) {
                return Collections.<String>emptyList().iterator();
            }
        };
        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
            StringWriter strw = new StringWriter();
            XMLStreamWriter2 w = getRepairingWriter(strw);
            w.setNamespaceContext(ctxt);
            w.writeStartElement("p", "root", "urn:1");
            w.writeStartElement("p", "c", "urn:2");
            w.writeAttribute("urn:1", "a", "1");
            w.writeAttribute("q", "urn:3", "b", "2");
            w.writeEndElement();
            w.writeEndElement();
            w.close();
            assertEquals("<p:root xmlns:p=\"urn:1\"><p:c xmlns:p=\"urn:2\" xmlns:ans1=\"urn:1\""
                    + " ans1:a=\"1\" xmlns:q=\"urn:3\" q:b=\"2\"/></p:root>", strw.toString());
        });
    }

    // Namespace can only be declared if start tag is still open
    @Test
    public void testRepairingQName() throws Exception
    {
        final QName masked = new QName("urn:1", "v", "p");
        final QName unbound = new QName("urn:3", "v", "q");

        StringWriter strw = new StringWriter();
        XMLStreamWriter2 w = _startMasked(strw, true);
        w.writeQName(masked);
        for (QName name : new QName[] { masked, unbound }) {
            if (name == masked) { // now declared, so can be used
                w.writeCharacters(" ");
                w.writeQName(name);
            } else {
                verifyException(assertThrows(XMLStreamException.class, () -> w.writeQName(name)),
                        "Can not declare namespace URI 'urn:3'");
            }
        }
        // Preceding empty element is not the one to add declaration to
        w.writeEmptyElement("e");
        verifyException(assertThrows(XMLStreamException.class, () -> w.writeQName(unbound)),
                "Can not declare namespace URI 'urn:3'");
        // but is for its own attributes
        w.writeEmptyElement("f");
        w.writeQNameAttribute("", "", "attr", unbound);
        w.writeEndDocument();
        w.close();
        assertEquals("<p:root xmlns:p=\"urn:1\"><p:c xmlns:p=\"urn:2\" xmlns:ans1=\"urn:1\">"
                + "ans1:v ans1:v<e/><f xmlns:q=\"urn:3\" attr=\"q:v\"/></p:c></p:root>",
                strw.toString());
    }

    // If suggested prefix can not be declared, another one may still be usable
    @Test
    public void testRepairingQNameOtherPrefix() throws Exception
    {
        StringWriter strw = new StringWriter();
        XMLStreamWriter2 w = getRepairingWriter(strw);
        w.writeStartElement("p", "root", "urn:1");
        w.writeCharacters("x ");
        w.writeQName(new QName("urn:1", "v", "q"));
        w.writeEndElement();
        w.close();
        assertEquals("<p:root xmlns:p=\"urn:1\">x p:v</p:root>", strw.toString());
    }

    // Prefix explicitly declared as unbound can not be declared again for same element
    @Test
    public void testRepairingUndeclaredPrefix() throws Exception
    {
        StringWriter strw = new StringWriter();
        XMLStreamWriter2 w = getRepairingWriter(strw);
        w.writeStartElement("root");
        w.writeNamespace("p", "");
        w.writeAttribute("p", "urn:1", "a", "1");
        w.writeEndElement();
        w.close();
        assertEquals("<root xmlns:p=\"\" xmlns:ans1=\"urn:1\" ans1:a=\"1\"/>", strw.toString());
    }

    @Test
    public void testPrefixAccessors() throws Exception
    {
        for (boolean repairing : new boolean[] { true, false }) {
            XMLStreamWriter2 w = _startMasked(new StringWriter(), repairing);
            assertNull(w.getPrefix("urn:1"));
            assertEquals("p", w.getPrefix("urn:2"));
            assertEquals(Collections.emptyList(), _prefixes(w, "urn:1"));
            assertEquals(Arrays.asList("p"), _prefixes(w, "urn:2"));
            w.writeEndElement();
            assertEquals("p", w.getPrefix("urn:1"));
            assertEquals(Arrays.asList("p"), _prefixes(w, "urn:1"));
        }
        // Same binding declared again: only to be reported once
        XMLStreamWriter2 w = getNonRepairingWriter(new StringWriter(), true);
        w.writeStartElement("p", "root", "urn:1");
        w.writeNamespace("p", "urn:1");
        w.writeStartElement("p", "c", "urn:1");
        w.writeNamespace("p", "urn:1");
        assertEquals("p", w.getPrefix("urn:1"));
        assertEquals(Arrays.asList("p"), _prefixes(w, "urn:1"));
    }

    private XMLStreamWriter2 _startMasked(StringWriter strw, boolean repairing) throws XMLStreamException
    {
        XMLStreamWriter2 w = repairing ? getRepairingWriter(strw) : getNonRepairingWriter(strw, true);
        w.writeStartElement("p", "root", "urn:1");
        w.writeNamespace("p", "urn:1");
        w.writeStartElement("p", "c", "urn:2");
        w.writeNamespace("p", "urn:2");
        return w;
    }

    private List<String> _prefixes(XMLStreamWriter2 w, String uri)
    {
        List<String> result = new ArrayList<>();
        for (Iterator<?> it = w.getNamespaceContext().getPrefixes(uri); it.hasNext(); ) {
            result.add((String) it.next());
        }
        return result;
    }
}

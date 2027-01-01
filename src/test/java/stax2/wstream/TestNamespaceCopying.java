package stax2.wstream;

import java.io.*;
import java.util.*;

import javax.xml.XMLConstants;
import javax.xml.namespace.NamespaceContext;
import javax.xml.namespace.QName;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.stream.*;
import javax.xml.transform.dom.DOMResult;

import org.codehaus.stax2.XMLStreamWriter2;

import com.fasterxml.aalto.out.StreamWriterBase;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests that namespaces are written to the output stream in namespace
 * repairing mode. See [WSTX-193] for details.
 *
 * @author Christopher Paul Simmons
 */
public class TestNamespaceCopying
    extends BaseWriterTest
{
    XMLInputFactory _inputFactory;
    XMLOutputFactory _outputFactory;
    XMLEventFactory _eventFactory;

  @BeforeEach
  protected void setUp() throws Exception {
      _outputFactory = getOutputFactory();
      setRepairing(_outputFactory, true);
      _eventFactory = getEventFactory();
      _inputFactory = getInputFactory();
  }

  @Test
  public void testStreamXMLNSDeclaration() throws Exception {
    final StringWriter stringWriter = new StringWriter();
    XMLEventWriter xmlWriter = _outputFactory.createXMLEventWriter(stringWriter);
    xmlWriter.add(_eventFactory.createStartDocument("UFT-8"));
    xmlWriter.add(_eventFactory.createStartElement("foo", "fooNS", "root", Collections.EMPTY_LIST.iterator(), Arrays.asList(_eventFactory.createNamespace("bar", "barNS")).iterator()));
    xmlWriter.add(_eventFactory.createNamespace("baz", "bazNS"));
    xmlWriter.add(_eventFactory.createCharacters("bar:qname"));
    xmlWriter.add(_eventFactory.createEndElement("foo", "fooNS", "root"));
    xmlWriter.add(_eventFactory.createEndDocument());

    // The document is just to inspect the result.
    final Document document = buildDocument(stringWriter.toString());

    Element documentElement = document.getDocumentElement();
    assertEquals("fooNS", getNamespaceForPrefix(documentElement, "foo"));
    // This line fails in 3.2.7
    assertEquals("barNS", getNamespaceForPrefix(documentElement, "bar"));
    assertEquals("bazNS", getNamespaceForPrefix(documentElement, "baz"));
  }

  private String getNamespaceForPrefix(final Element element, final String prefix) {
    return element.getAttributeNS("http://www.w3.org/2000/xmlns/", prefix);
  }

  private Document buildDocument(final String string) throws XMLStreamException, ParserConfigurationException {
    // Less painful to do this using XMLUnit if you use it.
    XMLEventReader reader = _inputFactory.createXMLEventReader(new StringReader(string));
    final DocumentBuilderFactory documentBuilder = DocumentBuilderFactory.newInstance();
    documentBuilder.setNamespaceAware(true);
    final Document document = documentBuilder.newDocumentBuilder().newDocument();
    XMLEventWriter writer = _outputFactory.createXMLEventWriter(new DOMResult(document));
    writer.add(reader);
    return document;
  }

  // // // Repairing mode: binding, generation of prefixes

  @Test
  public void testRepairingSuggestedPrefixes() throws Exception {
    StringWriter sw = new StringWriter();
    XMLStreamWriter2 w = getRepairingWriter(sw);
    w.setPrefix("p", "urn:p");
    w.setDefaultNamespace("urn:def");
    w.writeStartElement("urn:def", "root");
    w.writeStartElement("urn:p", "a");
    w.writeEmptyElement("urn:p", "b");
    w.writeEndElement();
    w.writeEmptyElement("urn:def", "c");
    w.writeEndElement();
    w.close();
    assertEquals("<root xmlns=\"urn:def\"><p:a xmlns:p=\"urn:p\"><p:b/></p:a><c/></root>",
        sw.toString());
  }

  @Test
  public void testRepairingGeneratedPrefixes() throws Exception {
    StringWriter sw = new StringWriter();
    XMLStreamWriter2 w = getRepairingWriter(sw);
    w.writeStartElement("urn:a", "root");
    w.writeAttribute("urn:b", "attr", "1");
    w.writeAttribute("urn:b", "attr2", "2");
    w.writeAttribute("", "plain", "3");
    w.writeEndElement();
    w.close();

    XMLStreamReader sr = constructStreamReader(_inputFactory, sw.toString());
    assertTokenType(START_ELEMENT, sr.next());
    assertEquals("root", sr.getLocalName());
    assertEquals("urn:a", sr.getNamespaceURI());
    // one for the element, another one shared by attributes
    assertEquals(2, sr.getNamespaceCount());
    assertEquals(3, sr.getAttributeCount());
    assertEquals("1", sr.getAttributeValue("urn:b", "attr"));
    assertEquals("2", sr.getAttributeValue("urn:b", "attr2"));
    assertEquals("3", sr.getAttributeValue(null, "plain"));
    sr.close();
  }

  @Test
  public void testRepairingConflictingPrefix() throws Exception {
    StringWriter sw = new StringWriter();
    XMLStreamWriter2 w = getRepairingWriter(sw);
    w.writeStartElement("p", "root", "urn:a");
    // Same prefix can not be used for different URI, must be replaced
    w.writeAttribute("p", "urn:b", "attr", "1");
    w.writeAttribute("xml", XMLConstants.XML_NS_URI, "lang", "en");
    w.writeIntAttribute("p", "urn:c", "number", 3);
    w.writeNamespace("p", "urn:ignored"); // already bound
    // but in child scope prefix may be re-bound
    w.writeEmptyElement("p", "leaf", "urn:b");
    w.writeEndElement();
    w.close();

    XMLStreamReader sr = constructStreamReader(_inputFactory, sw.toString());
    assertTokenType(START_ELEMENT, sr.next());
    assertEquals("urn:a", sr.getNamespaceURI());
    assertEquals("urn:a", sr.getNamespaceURI("p"));
    assertEquals("1", sr.getAttributeValue("urn:b", "attr"));
    assertEquals("en", sr.getAttributeValue(XMLConstants.XML_NS_URI, "lang"));
    assertEquals("3", sr.getAttributeValue("urn:c", "number"));
    assertTokenType(START_ELEMENT, sr.next());
    assertEquals("urn:b", sr.getNamespaceURI());
    assertEquals("p", sr.getPrefix());
    sr.close();
  }

  @Test
  public void testRepairingUndeclaresDefaultNamespace() throws Exception {
    StringWriter sw = new StringWriter();
    XMLStreamWriter2 w = getRepairingWriter(sw);
    w.writeStartElement("", "root", "urn:def");
    w.writeEmptyElement("", "leaf", "");
    w.writeEndElement();
    w.close();
    assertEquals("<root xmlns=\"urn:def\"><leaf xmlns=\"\"/></root>", sw.toString());
  }

  @Test
  public void testRepairingNullNamespace() throws Exception {
    for (int i = 0; i < 2; ++i) {
      StringWriter sw = new StringWriter();
      ByteArrayOutputStream bos = new ByteArrayOutputStream();
      XMLStreamWriter w = (i == 0) ? _outputFactory.createXMLStreamWriter(sw)
          : _outputFactory.createXMLStreamWriter(bos, "UTF-8");
      w.writeStartElement("", "root", "urn:def");
      w.writeStartElement(null, "a", null);
      w.writeEndElement();
      w.writeEmptyElement(null, "b");
      w.writeEndElement();
      w.close();
      assertEquals("<root xmlns=\"urn:def\"><a xmlns=\"\"/><b xmlns=\"\"/></root>",
          (i == 0) ? sw.toString() : bos.toString("UTF-8"));
    }
  }

  @Test
  public void testCurrentElementName() throws Exception {
    XMLStreamWriter2 w = getNonRepairingWriter(new StringWriter(), true);
    assertNull(currentName(w));
    w.setPrefix("p", "urn:p");
    w.writeStartElement("urn:p", "root");
    w.writeNamespace("p", "urn:p");
    verifyName(w, "urn:p", "root", "p");
    w.writeStartElement("a");
    w.writeDefaultNamespace("urn:def");
    verifyName(w, "", "a", "");
    w.writeStartElement("urn:def", "b");
    verifyName(w, "urn:def", "b", "");
    w.writeEndElement();
    w.writeEndElement();
    // Element instances are reused: must not see binding from "a" or "b"
    w.writeStartElement("c");
    verifyName(w, "", "c", "");
    w.writeStartElement("d");
    verifyName(w, "", "d", "");
    w.writeEndElement();
    w.writeEndElement();
    verifyName(w, "urn:p", "root", "p");
    w.writeEndElement();
    assertNull(currentName(w));
    w.close();
  }

  private static QName currentName(XMLStreamWriter2 w) {
    return ((StreamWriterBase) w).getCurrentElementName();
  }

  private static void verifyName(XMLStreamWriter2 w, String uri, String localName, String prefix) {
    QName name = currentName(w);
    assertEquals(new QName(uri, localName), name);
    // not included in equality comparison
    assertEquals(prefix, name.getPrefix());
  }

  @Test
  public void testRepairingQNameValues() throws Exception {
    StringWriter sw = new StringWriter();
    XMLStreamWriter2 w = getRepairingWriter(sw);
    w.writeStartElement("p", "root", "urn:p");
    w.writeQNameAttribute("", "", "bound", new QName("urn:p", "x", "p"));
    w.writeQNameAttribute("", "", "unbound", new QName("urn:q", "y", "q"));
    w.writeQNameAttribute("", "", "none", new QName("z"));
    w.writeEndElement();
    w.close();

    XMLStreamReader sr = constructStreamReader(_inputFactory, sw.toString());
    assertTokenType(START_ELEMENT, sr.next());
    assertEquals("p:x", sr.getAttributeValue(null, "bound"));
    assertEquals("q:y", sr.getAttributeValue(null, "unbound"));
    assertEquals("urn:q", sr.getNamespaceURI("q"));
    assertEquals("z", sr.getAttributeValue(null, "none"));
    sr.close();
  }

  // // // Non-repairing mode

  @Test
  public void testNonRepairingBoundPrefixes() throws Exception {
    StringWriter sw = new StringWriter();
    XMLStreamWriter2 w = getNonRepairingWriter(sw, true);
    w.setPrefix("p", "urn:p");
    w.setDefaultNamespace("urn:def");
    w.writeStartElement("urn:p", "root");
    w.writeNamespace("p", "urn:p");
    w.writeNamespace("", "urn:def");
    w.writeAttribute("urn:p", "a", "1");
    w.writeAttribute("", "b", "2");
    w.writeStartElement("urn:def", "child");
    w.writeEmptyElement("urn:p", "leaf");
    w.writeEmptyElement("urn:def", "leaf");
    w.writeEmptyElement("p", "leaf", "urn:p");
    w.writeEndElement();
    w.writeEndElement();
    w.close();
    assertEquals("<p:root xmlns:p=\"urn:p\" xmlns=\"urn:def\" p:a=\"1\" b=\"2\">"
        + "<child><p:leaf/><leaf/><p:leaf/></child></p:root>", sw.toString());
  }

  /**
   * Passing null as default namespace means "no namespace", same as empty String
   */
  @Test
  public void testNonRepairingNullDefaultNamespace() throws Exception {
    for (int i = 0; i < 2; ++i) {
      StringWriter sw = new StringWriter();
      ByteArrayOutputStream bos = new ByteArrayOutputStream();
      XMLStreamWriter2 w = (i == 0) ? getNonRepairingWriter(sw, true)
          : getNonRepairingWriter(bos, "UTF-8", true);
      w.writeStartElement("", "root", "urn:def");
      w.writeDefaultNamespace("urn:def");
      w.writeStartElement("", "a", "");
      w.writeDefaultNamespace(null);
      // Lookups need to work, too
      assertEquals("", w.getNamespaceContext().getNamespaceURI(""));
      assertNull(w.getPrefix("urn:def"));
      w.writeEmptyElement("", "b");
      w.writeEndElement();
      w.setDefaultNamespace(null);
      assertNull(w.getPrefix("urn:def"));
      w.writeEndElement();
      w.close();
      assertEquals("<root xmlns=\"urn:def\"><a xmlns=\"\"><b/></a></root>",
          (i == 0) ? sw.toString() : bos.toString("UTF-8"));
    }
  }

  @Test
  public void testNonRepairingUnboundURIs() throws Exception {
    XMLStreamWriter2 w = getNonRepairingWriter(new StringWriter(), true);
    w.writeStartElement("root");
    verifyException(assertThrows(XMLStreamException.class,
        () -> w.writeAttribute("urn:x", "attr", "value")), "Unbound namespace URI");
    verifyException(assertThrows(XMLStreamException.class,
        () -> w.writeStartElement("urn:x", "elem")), "Unbound namespace URI");
    verifyException(assertThrows(XMLStreamException.class,
        () -> w.writeEmptyElement("urn:x", "elem")), "Unbound namespace URI");
  }

  // // // Functionality shared by both modes

  @Test
  public void testNamespaceContextAccess() throws Exception {
    for (int i = 0; i < 2; ++i) {
      StringWriter sw = new StringWriter();
      XMLStreamWriter2 w = (i == 0) ? getNonRepairingWriter(sw, true) : getRepairingWriter(sw);
      w.setNamespaceContext(new SingleBindingContext("ext", "urn:ext"));
      w.writeStartElement("", "root", "urn:def");
      w.writeDefaultNamespace("urn:def");
      w.writeNamespace("a", "urn:shared");
      w.writeNamespace("b", "urn:shared");
      w.writeStartElement("", "child", "urn:def");
      w.writeNamespace("c", "urn:c");

      NamespaceContext ctxt = w.getNamespaceContext();
      assertEquals("urn:def", ctxt.getNamespaceURI(""));
      assertEquals("urn:shared", ctxt.getNamespaceURI("a"));
      assertEquals("urn:c", ctxt.getNamespaceURI("c"));
      assertEquals("urn:ext", ctxt.getNamespaceURI("ext"));
      assertNull(ctxt.getNamespaceURI("unknown"));
      assertEquals("", ctxt.getPrefix("urn:def"));
      assertEquals("c", ctxt.getPrefix("urn:c"));
      assertEquals("ext", ctxt.getPrefix("urn:ext"));
      assertNull(ctxt.getPrefix("urn:unknown"));
      assertEquals(prefixes("a", "b"), prefixes(ctxt, "urn:shared"));
      assertEquals(prefixes(""), prefixes(ctxt, "urn:def"));
      assertEquals(prefixes("ext"), prefixes(ctxt, "urn:ext"));
      assertEquals(prefixes(), prefixes(ctxt, "urn:unknown"));

      // Externally bound prefix can be used without declaring it
      w.writeAttribute("urn:ext", "attr", "x");
      verifyException(assertThrows(XMLStreamException.class,
          () -> w.setNamespaceContext(null)), "setNamespaceContext");
      w.writeEndElement();
      // Child bindings are not visible any more
      assertNull(ctxt.getPrefix("urn:c"));
      w.writeEndElement();
      w.close();
      assertEquals("<root xmlns=\"urn:def\" xmlns:a=\"urn:shared\" xmlns:b=\"urn:shared\">"
          + "<child xmlns:c=\"urn:c\" ext:attr=\"x\"/></root>", sw.toString());
    }
  }

  @Test
  public void testInvalidPrefixBindings() throws Exception {
    for (int i = 0; i < 2; ++i) {
      XMLStreamWriter2 w = (i == 0) ? getNonRepairingWriter(new StringWriter(), true)
          : getRepairingWriter(new StringWriter());
      // Redundant but legal ones:
      w.setPrefix("xml", XMLConstants.XML_NS_URI);
      w.setPrefix("xmlns", XMLConstants.XMLNS_ATTRIBUTE_NS_URI);

      verifyException(assertThrows(XMLStreamException.class,
          () -> w.setPrefix("xml", "urn:x")), "redeclare prefix xml");
      verifyException(assertThrows(XMLStreamException.class,
          () -> w.setPrefix("xmlns", "urn:x")), "declare prefix xmlns");
      verifyException(assertThrows(XMLStreamException.class,
          () -> w.setPrefix("p", XMLConstants.XML_NS_URI)), "bind URI");
      verifyException(assertThrows(XMLStreamException.class,
          () -> w.setPrefix("p", XMLConstants.XMLNS_ATTRIBUTE_NS_URI)), "bind URI");
      assertThrows(XMLStreamException.class, () -> w.setPrefix("p", ""));
      assertThrows(NullPointerException.class, () -> w.setPrefix(null, "urn:x"));
      assertThrows(NullPointerException.class, () -> w.setPrefix("p", null));

      // And declarations need an open start element
      assertThrows(XMLStreamException.class, () -> w.writeNamespace("p", "urn:x"));
      assertThrows(XMLStreamException.class, () -> w.writeDefaultNamespace("urn:x"));
      assertThrows(XMLStreamException.class, () -> w.writeAttribute("urn:x", "a", "v"));
      assertThrows(XMLStreamException.class, () -> w.writeAttribute("p", "urn:x", "a", "v"));
    }
  }

  private static Set<String> prefixes(String... prefixes) {
    return new HashSet<>(Arrays.asList(prefixes));
  }

  private static Set<String> prefixes(NamespaceContext ctxt, String uri) {
    Set<String> result = new HashSet<>();
    Iterator<?> it = ctxt.getPrefixes(uri);
    while (it.hasNext()) {
      result.add((String) it.next());
    }
    return result;
  }

  private static class SingleBindingContext implements NamespaceContext {
    private final String _prefix, _uri;

    SingleBindingContext(String prefix, String uri) {
      _prefix = prefix;
      _uri = uri;
    }

    @Override
    public String getNamespaceURI(String prefix) {
      return _prefix.equals(prefix) ? _uri : null;
    }

    @Override
    public String getPrefix(String uri) {
      return _uri.equals(uri) ? _prefix : null;
    }

    @Override
    public Iterator<String> getPrefixes(String uri) {
      return (_uri.equals(uri) ? Collections.singletonList(_prefix)
          : Collections.<String>emptyList()).iterator();
    }
  }
}

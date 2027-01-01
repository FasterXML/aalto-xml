package stax2.vwstream;

import java.io.*;
import java.util.*;

import javax.xml.namespace.QName;
import javax.xml.stream.*;

import org.codehaus.stax2.XMLStreamReader2;
import org.codehaus.stax2.XMLStreamWriter2;
import org.codehaus.stax2.validation.*;

import com.fasterxml.aalto.out.StreamWriterBase;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for element-level validation on the writer side: structural
 * checks driven by the {@code validateElementStart} /
 * {@code validateElementAndAttributes} / {@code validateElementEnd}
 * callbacks. Complements {@link TestAttributeValidation}.
 */
public class TestElementValidation
    extends BaseOutputTest
{
    final String ROOT_ONLY_DTD = "<!ELEMENT root EMPTY>\n";

    final String ROOT_CHILD_DTD =
            "<!ELEMENT root (child)>\n"
          + "<!ELEMENT child EMPTY>\n";

    @Test
    public void testValidRootElement() throws XMLStreamException
    {
        _testValidRootElement(true, false);
        _testValidRootElement(true, true);
    }

    private void _testValidRootElement(boolean nsAware, boolean repairing) throws XMLStreamException
    {
        StringWriter strw = new StringWriter();

        // <root/> via writeEmptyElement
        XMLStreamWriter2 sw = getDTDValidatingWriter(strw, ROOT_ONLY_DTD, nsAware, repairing);
        sw.writeEmptyElement("root");
        sw.writeEndDocument();
        sw.close();

        // <root></root> via writeStartElement + writeEndElement
        strw = new StringWriter();
        sw = getDTDValidatingWriter(strw, ROOT_ONLY_DTD, nsAware, repairing);
        sw.writeStartElement("root");
        sw.writeEndElement();
        sw.writeEndDocument();
        sw.close();
    }

    @Test
    public void testInvalidRootElement() throws XMLStreamException
    {
        _testInvalidRootElement(true, false);
        _testInvalidRootElement(true, true);
    }

    private void _testInvalidRootElement(boolean nsAware, boolean repairing) throws XMLStreamException
    {
        String modeDesc = String.format("[ns-aware? %s, repairing? %s]", nsAware, repairing);

        // DTD only declares <root>; "wrong" is not declared.
        StringWriter strw = new StringWriter();
        XMLStreamWriter2 sw = getDTDValidatingWriter(strw, ROOT_ONLY_DTD, nsAware, repairing);
        try {
            sw.writeStartElement("wrong");
            fail(modeDesc + " Expected a validation exception writing an undeclared root element");
        } catch (XMLValidationException vex) {
            verifyException(vex, "Undefined element <wrong>");
        }
    }

    @Test
    public void testValidChildElement() throws XMLStreamException
    {
        _testValidChildElement(true, false);
        _testValidChildElement(true, true);
    }

    private void _testValidChildElement(boolean nsAware, boolean repairing) throws XMLStreamException
    {
        StringWriter strw = new StringWriter();
        XMLStreamWriter2 sw = getDTDValidatingWriter(strw, ROOT_CHILD_DTD, nsAware, repairing);
        sw.writeStartElement("root");
        sw.writeEmptyElement("child");
        sw.writeEndElement();
        sw.writeEndDocument();
        sw.close();
    }

    @Test
    public void testInvalidChildElement() throws XMLStreamException
    {
        _testInvalidChildElement(true, false);
        _testInvalidChildElement(true, true);
    }

    private void _testInvalidChildElement(boolean nsAware, boolean repairing) throws XMLStreamException
    {
        String modeDesc = String.format("[ns-aware? %s, repairing? %s]", nsAware, repairing);

        StringWriter strw = new StringWriter();
        XMLStreamWriter2 sw = getDTDValidatingWriter(strw, ROOT_CHILD_DTD, nsAware, repairing);
        sw.writeStartElement("root");
        try {
            sw.writeEmptyElement("wrong");
            fail(modeDesc + " Expected a validation exception writing an undeclared child element");
        } catch (XMLValidationException vex) {
            verifyException(vex, "Undefined element <wrong>");
        }
    }

    @Test
    public void testMissingRequiredChild() throws XMLStreamException
    {
        _testMissingRequiredChild(true, false);
        _testMissingRequiredChild(true, true);
    }

    private void _testMissingRequiredChild(boolean nsAware, boolean repairing) throws XMLStreamException
    {
        String modeDesc = String.format("[ns-aware? %s, repairing? %s]", nsAware, repairing);

        // Open <root> then close it without writing the required <child>.
        StringWriter strw = new StringWriter();
        XMLStreamWriter2 sw = getDTDValidatingWriter(strw, ROOT_CHILD_DTD, nsAware, repairing);
        sw.writeStartElement("root");
        try {
            sw.writeEndElement();
            fail(modeDesc + " Expected a validation exception when closing element with missing required child");
        } catch (XMLValidationException vex) {
            // 18-May-2026, tatu: Extra space in there until Woodstox 7.2, so:
            verifyException(vex, "element </root>: Expected");
            verifyException(vex, "<child>");
        }
    }

    @Test
    public void testTextInEmptyElement() throws XMLStreamException
    {
        _testTextInEmptyElement(true, false);
        _testTextInEmptyElement(true, true);
    }

    private void _testTextInEmptyElement(boolean nsAware, boolean repairing) throws XMLStreamException
    {
        String modeDesc = String.format("[ns-aware? %s, repairing? %s]", nsAware, repairing);

        // <root> is declared EMPTY; writing character content must fail.
        // This exercises validateElementAndAttributes returning CONTENT_ALLOW_NONE
        // when the start tag closes.
        StringWriter strw = new StringWriter();
        XMLStreamWriter2 sw = getDTDValidatingWriter(strw, ROOT_ONLY_DTD, nsAware, repairing);
        sw.writeStartElement("root");
        try {
            sw.writeCharacters("nope");
            fail(modeDesc + " Expected a validation exception writing text into EMPTY element");
        } catch (XMLValidationException vex) {
            verifyException(vex, "Element <root> has EMPTY");
            // expected
        } catch (XMLStreamException sex) {
            // Aalto's structural checker may surface this as a plain stream exception
            // before the validator gets a chance; accept either as long as it fails.
            assertTrue(sex.getMessage() != null && !sex.getMessage().isEmpty(),
                    modeDesc + " Expected non-empty error message");
        }
    }

    @Test
    public void testNamesPassedToValidator() throws XMLStreamException
    {
        for (int i = 0; i < 2; ++i) {
            XMLOutputFactory f = getOutputFactory();
            f.setProperty(XMLOutputFactory.IS_REPAIRING_NAMESPACES, i == 1);
            XMLStreamWriter2 sw = (XMLStreamWriter2) f.createXMLStreamWriter(new StringWriter());
            NameCollector collector = new NameCollector();
            sw.validateAgainst(collector);
            sw.writeStartElement("p", "root", "urn:p");
            sw.writeEmptyElement("p", "empty", "urn:p");
            sw.writeStartElement("", "leaf", "");
            sw.writeEndElement();
            sw.writeEndElement();
            sw.close();
            assertEquals(Arrays.asList(
                    "start:p:{urn:p}root", "start:p:{urn:p}empty", "end:p:{urn:p}empty",
                    "start::{}leaf", "end::{}leaf", "end:p:{urn:p}root"), collector.names);
        }
    }

    /**
     * Elements written without specifying namespace are in the default namespace,
     * if one is bound: validator must see the same URI for both start and end
     */
    @Test
    public void testDefaultNamespacePassedToValidator() throws XMLStreamException
    {
        for (int i = 0; i < 2; ++i) {
            XMLOutputFactory f = getOutputFactory();
            f.setProperty(XMLOutputFactory.IS_REPAIRING_NAMESPACES, i == 1);
            StringWriter strw = new StringWriter();
            XMLStreamWriter2 sw = (XMLStreamWriter2) f.createXMLStreamWriter(strw);
            NameCollector collector = new NameCollector();
            sw.validateAgainst(collector);
            sw.writeStartElement("", "root", "urn:def");
            sw.writeDefaultNamespace("urn:def"); // no-op for repairing
            sw.writeStartElement("a");
            sw.writeEmptyElement("b");
            sw.writeEndElement();
            sw.writeEndElement();
            sw.close();
            assertEquals("<root xmlns=\"urn:def\"><a><b/></a></root>", strw.toString());
            assertEquals(Arrays.asList(
                    "start::{urn:def}root", "start::{urn:def}a", "start::{urn:def}b",
                    "end::{urn:def}b", "end::{urn:def}a", "end::{urn:def}root"), collector.names);
        }
    }

    /**
     * Calling <code>setDefaultNamespace()</code> does not declare anything in output,
     * so it must not affect namespace of elements written without specifying one
     */
    @Test
    public void testUndeclaredDefaultNamespaceNotPassedToValidator() throws XMLStreamException
    {
        XMLOutputFactory f = getOutputFactory();
        f.setProperty(XMLOutputFactory.IS_REPAIRING_NAMESPACES, false);
        for (int i = 0; i < 2; ++i) {
            StringWriter strw = new StringWriter();
            XMLStreamWriter2 sw = (XMLStreamWriter2) f.createXMLStreamWriter(strw);
            NameCollector collector = new NameCollector();
            sw.validateAgainst(collector);
            sw.writeStartElement("root");
            if (i == 0) {
                sw.setDefaultNamespace("urn:a");
                sw.writeStartElement("urn:a", "a");
                sw.writeDefaultNamespace("urn:a");
                sw.writeEndElement();
            } else { // copying does the same
                XMLStreamReader2 sr = constructNsStreamReader("<a xmlns='urn:a'></a>", true);
                while (sr.next() != XMLStreamConstants.END_DOCUMENT) {
                    sw.copyEventFromReader(sr, false);
                }
                sr.close();
            }
            sw.writeStartElement("b");
            assertEquals(new QName("b"), ((StreamWriterBase) sw).getCurrentElementName());
            sw.writeEndElement();
            sw.writeEmptyElement("c");
            sw.writeEndElement();
            sw.close();
            assertEquals("<root><a xmlns=\"urn:a\"/><b/><c/></root>", strw.toString());
            assertEquals(Arrays.asList(
                    "start::{}root", "start::{urn:a}a", "end::{urn:a}a",
                    "start::{}b", "end::{}b", "start::{}c", "end::{}c",
                    "end::{}root"), collector.names);
        }
    }

    /**
     * Element is closed even if validator reports a problem at its end: must not
     * be closed again when closing the writer
     */
    @Test
    public void testCloseAfterFailedElementEnd() throws XMLStreamException
    {
        for (int i = 0; i < 2; ++i) {
            StringWriter strw = new StringWriter();
            XMLStreamWriter2 sw = (XMLStreamWriter2) getOutputFactory().createXMLStreamWriter(strw);
            sw.validateAgainst(new NameCollector() {
                @Override
                public int validateElementEnd(String localName, String uri, String prefix) {
                    if (localName.equals("bad")) {
                        throw new IllegalStateException("Failed: " + localName);
                    }
                    return super.validateElementEnd(localName, uri, prefix);
                }
            });
            sw.writeStartElement("root");
            if (i == 0) {
                sw.writeStartElement("bad");
                verifyException(assertThrows(IllegalStateException.class,
                        () -> sw.writeEndElement()), "Failed: bad");
            } else {
                sw.writeEmptyElement("bad");
                verifyException(assertThrows(IllegalStateException.class,
                        () -> sw.writeCharacters("text")), "Failed: bad");
            }
            sw.close();
            assertEquals("<root><bad/></root>", strw.toString());
        }
    }

    /**
     * Validator that accepts everything, and keeps track of element names
     */
    private static class NameCollector extends XMLValidator implements XMLValidationSchema
    {
        final List<String> names = new ArrayList<>();

        @Override
        public XMLValidator createValidator(ValidationContext ctxt) { return this; }

        @Override
        public String getSchemaType() { return "test"; }

        @Override
        public XMLValidationSchema getSchema() { return this; }

        @Override
        public void validateElementStart(String localName, String uri, String prefix) {
            names.add("start:" + prefix + ":{" + uri + "}" + localName);
        }

        @Override
        public int validateElementEnd(String localName, String uri, String prefix) {
            names.add("end:" + prefix + ":{" + uri + "}" + localName);
            return CONTENT_ALLOW_ANY_TEXT;
        }

        @Override
        public String validateAttribute(String localName, String uri, String prefix, String value) {
            return null;
        }

        @Override
        public String validateAttribute(String localName, String uri, String prefix,
                char[] valueChars, int valueStart, int valueEnd) {
            return null;
        }

        @Override
        public int validateElementAndAttributes() { return CONTENT_ALLOW_ANY_TEXT; }

        @Override
        public void validateText(String text, boolean lastTextSegment) { }

        @Override
        public void validateText(char[] cbuf, int textStart, int textEnd, boolean lastTextSegment) { }

        @Override
        public void validationCompleted(boolean eod) { }

        @Override
        public String getAttributeType(int index) { return null; }

        @Override
        public int getIdAttrIndex() { return -1; }

        @Override
        public int getNotationAttrIndex() { return -1; }
    }
}

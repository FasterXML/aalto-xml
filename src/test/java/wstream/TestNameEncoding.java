package wstream;

import java.io.*;
import java.util.*;

import javax.xml.stream.*;

import org.codehaus.stax2.*;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * These tests try to specifically verify that name encoding and decoding
 * work as expected. Although basic Stax or Stax2 test should cover
 * some aspects, they may not force exact stream reader implementations
 * to use and thus might not uncover all problems Aalto may have.
 */
public class TestNameEncoding
    extends base.BaseTestCase
{
    // // // First, valid names for different classes of encodings

    final static String NAME_ASCII = "_a123";
    // "A" and second "c" of "Accents" with some decorations...
    final static String NAME_LATIN1 = "\u00C0"+"c\u00C7ents_";
    final static String NAME_UTF8 = "\u0c12\u114c_x";

    // // // And then similarly invalid ones
    // // // (note: ensured to be invalid in xml 1.1, too, to minimize
    // // // problems if and when parser supports 1.1)

    final static String INVALID_NAME_ASCII = "a b"; // no spaces
    final static String INVALID_NAME2_ASCII = "a:b"; // no no spaces
    final static String INVALID_NAME_LATIN1 = "abc\u00BEx"; // ctrl-char
    final static String INVALID_NAME_UTF8 = "+a\u2ff0";

    @Test
    public void testValidElemNameEncodingUtf8()
        throws Exception
    {
        verifyValidElemName(NAME_ASCII, ENC_UTF8);
        verifyValidElemName(NAME_LATIN1, ENC_UTF8);
        verifyValidElemName(NAME_UTF8, ENC_UTF8);
    }

    @Test
    public void testValidElemNameEncodingLatin1()
        throws Exception
    {
        verifyValidElemName(NAME_ASCII, ENC_LATIN1);
        verifyValidElemName(NAME_LATIN1, ENC_LATIN1);
    }

    @Test
    public void testValidElemNameEncodingAscii()
        throws Exception
    {
        verifyValidElemName(NAME_ASCII, ENC_ASCII);
    }

    // // // Then tests for invalid name chars

    @Test
    public void testInvalidElemNameEncodingUtf8()
        throws Exception
    {
        /* With UTF-8, only invalidity itself matters, as
         * all legal Unicode chars can be encoded
         */
        verifyInvalidElemName(INVALID_NAME_ASCII, ENC_UTF8);
        verifyInvalidElemName(INVALID_NAME_LATIN1, ENC_UTF8);
        verifyInvalidElemName(INVALID_NAME_UTF8, ENC_UTF8);
    }

    @Test
    public void testInvalidElemNameEncodingLatin1()
        throws Exception
    {
        /* Validity checks should fail for Latin1/Ascii expressable Strings
         * that contain non-name chars:
         */
        verifyInvalidElemName(INVALID_NAME_ASCII, ENC_LATIN1);
        verifyInvalidElemName(INVALID_NAME_LATIN1, ENC_LATIN1);

        /* With Latin1, chars beyond 8-bit range can't be encoded;
         * hence otherwise valid UTF-8 name should fail
         */
        verifyInvalidElemName(NAME_UTF8, ENC_LATIN1);
    }

    @Test
    public void testInvalidElemNameEncodingAscii()
        throws Exception
    {
        /* Validity checks should fail for Ascii expressable Strings
         * that contain non-name chars:
         */
        verifyInvalidElemName(INVALID_NAME_ASCII, ENC_ASCII);

        /* With Ascii, chars beyond 8-bit range can't be encoded;
         * hence otherwise valid Latin1/UTF-8 name should fail
         */
        verifyInvalidElemName(NAME_LATIN1, ENC_ASCII);
        verifyInvalidElemName(NAME_UTF8, ENC_ASCII);
    }

    /*
    ////////////////////////////////////////////////////////
    // Helper methods
    ////////////////////////////////////////////////////////
     */

    void verifyValidElemName(String name, String enc)
        throws IOException, XMLStreamException
    {
        verifyValidElemName(writeSimpleDoc(name, enc), name);
    }

    void verifyInvalidElemName(String name, String enc)
        throws IOException, XMLStreamException
    {
        try {
            writeSimpleDoc(name, enc);
            fail("Expected exception for invalid element name ("+name+"), encoding "+enc);
        } catch (XMLStreamException xse) {
            String msg = xse.getMessage();
            String exp1 = "invalid name";
            String exp2 = "illegal name";

            String lmsg = msg.toLowerCase();
            if (lmsg.indexOf(exp1) < 0 && lmsg.indexOf(exp2) < 0) {
                fail("Received exception for name \""+name+"\", encoding enc; but message did not contain fragment '"+exp1+"' or fragment '"+exp2+"'. Instead was: "+msg);
            }
        }
    }

    byte[] writeSimpleDoc(String name, String enc)
        throws IOException, XMLStreamException
    {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        XMLStreamWriter sw = newOutputFactory().createXMLStreamWriter(bos, enc);
        sw.writeStartDocument(enc, "1.0");
        sw.writeStartElement(name);
        sw.writeEndElement();
        sw.writeEndDocument();
        sw.close();
        bos.close();
        return bos.toByteArray();
    }

    void verifyValidElemName(byte[] content, String name)
        throws IOException, XMLStreamException
    {
        // note: must specify encoding so parsers knows which decoder to use
        XMLStreamReader sr = createReader(content, name);
        assertTokenType(START_DOCUMENT, sr.getEventType());
        assertTokenType(START_ELEMENT, sr.next());
        assertEquals(name, sr.getLocalName());
        assertTokenType(END_ELEMENT, sr.next());
        assertEquals(name, sr.getLocalName());
        assertTokenType(END_DOCUMENT, sr.next());
        sr.close();
    }

    XMLStreamReader createReader(byte[] content, String enc)
        throws IOException, XMLStreamException
    {
        // Let's ensure it's a new factory, to minimize caching probs
        XMLInputFactory2 f = newInputFactory();
        return f.createXMLStreamReader(new ByteArrayInputStream(content));
    }

    /*
    ////////////////////////////////////////////////////////
    // Tests for prefixed names, symbol table handling
    ////////////////////////////////////////////////////////
     */

    // Last one is handled by char-backed writer, others by byte-backed ones
    private final static String[] ENCODINGS = {
        ENC_UTF8, ENC_LATIN1, ENC_ASCII, "UTF-16BE"
    };

    @Test
    public void testPrefixedNames() throws Exception
    {
        for (String name : new String[] { NAME_ASCII, NAME_LATIN1, NAME_UTF8 }) {
            verifyNames(newOutputFactory(), ENC_UTF8, name, Arrays.asList(name, "x"));
            verifyNames(newOutputFactory(), "UTF-16BE", name, Arrays.asList(name, "x"));
        }
        verifyNames(newOutputFactory(), ENC_LATIN1, NAME_LATIN1, Arrays.asList(NAME_LATIN1, "x"));
        verifyNames(newOutputFactory(), ENC_ASCII, NAME_ASCII, Arrays.asList(NAME_ASCII, "x"));
    }

    /**
     * Enough names to make symbol table grow; second round will use names
     * merged in factory's shared table.
     */
    @Test
    public void testManyNames() throws Exception
    {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < 2000; ++i) {
            names.add("name" + Integer.toString(i * 7919, 36));
        }
        for (String enc : ENCODINGS) {
            XMLOutputFactory2 f = newOutputFactory();
            verifyNames(f, enc, "ns", names);
            verifyNames(f, enc, "ns", names);
        }
    }

    /**
     * "Aa" and "BB" have same hash code, so all combinations collide
     */
    @Test
    public void testCollidingNames() throws Exception
    {
        List<String> names = Arrays.asList("");
        for (int i = 0; i < 6; ++i) {
            List<String> next = new ArrayList<>();
            for (String base : names) {
                next.add(base + "Aa");
                next.add(base + "BB");
            }
            names = next;
        }
        assertEquals(64, names.size());
        for (String enc : ENCODINGS) {
            XMLOutputFactory2 f = newOutputFactory();
            verifyNames(f, enc, "ns", names);
            verifyNames(f, enc, "ns", names);
        }
    }

    /**
     * Names that do not fit in output buffer need special handling
     */
    @Test
    public void testLongNames() throws Exception
    {
        for (int length : new int[] { 1000, 3990, 9000 }) {
            char[] ch = new char[length];
            Arrays.fill(ch, 'n');
            String name = new String(ch);
            for (String enc : ENCODINGS) {
                verifyNames(newOutputFactory(), enc, "ns", Arrays.asList(name, "x", name + "2"));
            }
        }
    }

    @Test
    public void testInvalidPrefixesAndSurrogates() throws Exception
    {
        for (String enc : new String[] { ENC_UTF8, ENC_LATIN1, ENC_ASCII }) {
            XMLStreamWriter sw = newOutputFactory().createXMLStreamWriter(new ByteArrayOutputStream(), enc);
            sw.writeStartElement("root");
            verifyException(assertThrows(XMLStreamException.class,
                    () -> sw.writeAttribute("a b", "urn:x", "attr", "")), "invalid name");
            verifyException(assertThrows(XMLStreamException.class,
                    () -> sw.writeAttribute("", "")), "empty name");
            // Unpaired surrogates: second half first; missing second half
            for (String name : new String[] { "\uDE00", "\uD83D", "a\uDE00", "a\uD83D" }) {
                verifyException(assertThrows(XMLStreamException.class,
                        () -> sw.writeAttribute(name, "")), "surrogate");
            }
        }
    }

    /**
     * Writes document with given names used for elements and attributes,
     * both with and without prefix, and verifies they are read back as is.
     */
    private void verifyNames(XMLOutputFactory2 f, String enc, String prefix, List<String> names)
        throws Exception
    {
        final String URI = "urn:names";
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        XMLStreamWriter sw = f.createXMLStreamWriter(bos, enc);
        sw.writeStartDocument(enc, "1.0");
        sw.writeStartElement("root");
        sw.writeNamespace(prefix, URI);
        for (String name : names) {
            sw.writeStartElement(prefix, name, URI);
            sw.writeAttribute(name, "1");
            sw.writeAttribute(prefix, URI, name, "2");
            sw.writeCharacters("");
            sw.writeEndElement();
            sw.writeEmptyElement(name);
        }
        sw.writeEndElement();
        sw.writeEndDocument();
        sw.close();

        XMLStreamReader sr = createReader(bos.toByteArray(), enc);
        assertTokenType(START_ELEMENT, sr.next());
        for (String name : names) {
            assertTokenType(START_ELEMENT, sr.next());
            assertEquals(name, sr.getLocalName());
            assertEquals(prefix, sr.getPrefix());
            assertEquals(2, sr.getAttributeCount());
            assertEquals("1", sr.getAttributeValue(0));
            assertEquals(name, sr.getAttributeLocalName(0));
            assertEquals("2", sr.getAttributeValue(URI, name));
            assertTokenType(END_ELEMENT, sr.next());
            assertTokenType(START_ELEMENT, sr.next());
            assertEquals(name, sr.getLocalName());
            assertTokenType(END_ELEMENT, sr.next());
        }
        assertTokenType(END_ELEMENT, sr.next());
        sr.close();
    }
}

package stax2.wstream;

import java.io.*;
import java.math.BigDecimal;
import java.math.BigInteger;

import javax.xml.namespace.QName;
import javax.xml.stream.*;

import org.codehaus.stax2.*;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit test suite that focuses on testing additional methods that
 * StAX2 has for stream writers.
 */
public class TestStreamWriter
    extends BaseWriterTest
{
    /*
    //////////////////////////////////////////////////////////
    // First tests for simple accessors
    //////////////////////////////////////////////////////////
     */

    @Test
    public void testGetEncoding()
        throws XMLStreamException
    {
        // Let's test with US-ASCII for fun
        final String ENC = "US-ASCII";

        for (int isWriter = 0; isWriter < 2; ++isWriter) {
            for (int i = 0; i < 3; ++i) {
                boolean ns = (i > 0);
                boolean repairing = (i == 2);
                XMLOutputFactory2 of = getFactory(ns, repairing);
                XMLStreamWriter2 w;

                if (isWriter > 0) {
                    StringWriter strw = new StringWriter();
                    w = of.createXMLStreamWriter(strw, ENC);
                } else {
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    w = (XMLStreamWriter2)of.createXMLStreamWriter(bos, ENC);
                }
                assertEquals(ENC, w.getEncoding());
                // Need to output something, otherwise it'll be empty doc
                w.writeEmptyElement("root");
                w.close();

                /* Ok good, but how about the case where it's only
                 * passed for writeStartDocument()? Note: when wrapping
                 * a stream, factory has to use default (UTF-8).
                 */
                if (isWriter > 0) {
                    StringWriter strw = new StringWriter();
                    w = (XMLStreamWriter2)of.createXMLStreamWriter(strw);
                    w.writeStartDocument(ENC, "1.0");
                    assertEquals(ENC, w.getEncoding());
                } else {
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    w = (XMLStreamWriter2)of.createXMLStreamWriter(bos);
                    w.writeStartDocument(ENC, "1.0");
                    assertEquals("UTF-8", w.getEncoding());
                }
                w.writeEmptyElement("root");
                w.close();
            }
        }
    }

    /**
     * Additional tests based on [WSTX-146]; JDK may report legacy
     * encoding names, we shouldn't report those but rather IANA
     * approved canonical equivalents.
     */
    @Test
    public void testLegacyEncodings()
        throws Exception
    {
        String[] encs = new String[] { "UTF-8", "US-ASCII", "ISO-8859-1" };

        XMLOutputFactory2 outf = getFactory(true, false);
        XMLInputFactory2 inf = newInputFactory();

        for (int i = 0; i < encs.length; ++i) {
            String enc = encs[i];
            ByteArrayOutputStream os = new ByteArrayOutputStream();
            XMLStreamWriter sw = outf.createXMLStreamWriter(new OutputStreamWriter(os, enc));
            sw.writeStartDocument("1.0");
            sw.writeEmptyElement("foo");
            sw.writeEndDocument();
            // Parse it and check the encoding
            XMLStreamReader sr = inf.createXMLStreamReader(new ByteArrayInputStream(os.toByteArray()));
            String act = sr.getCharacterEncodingScheme();
            if (!enc.equals(act)) {
                fail("Expected encoding to be returned correctly as \""+enc+"\", got \""+act+"\"");
            }
        }
    }

    /**
     * Since Woodstox doesn't yet actually implement the method, we'll
     * just call the method and do not expect and exception. Returned
     * object (or lack thereof) is not inspected
     */
    @Test
    public void testGetLocation()
        throws XMLStreamException
    {
        for (int i = 0; i < 3; ++i) {
            boolean ns = (i > 0);
            boolean repairing = (i == 2);
            XMLOutputFactory2 of = getFactory(ns, repairing);
            StringWriter strw = new StringWriter();
            XMLStreamWriter2 w = (XMLStreamWriter2)of.createXMLStreamWriter(strw);
            XMLStreamLocation2 loc = w.getLocation();
            assertNotNull(loc);
            // Need to output something, otherwise it'll be empty doc
            w.writeEmptyElement("root");
            w.close();
        }
    }
        
    /*
    //////////////////////////////////////////////////////////
    // Then new output methods, or improved existing ones
    //////////////////////////////////////////////////////////
     */

    @Test
    public void testCData()
        throws XMLStreamException
    {
        final String CDATA_TEXT = "Let's test it with some ] ]> data; <tag>s and && chars and all!";

        for (int i = 0; i < 2; ++i) {
            boolean ns = (i > 0);
            StringWriter strw = new StringWriter();
            XMLStreamWriter2 w = getNonRepairingWriter(strw, ns);
            
            w.writeStartDocument();
            w.writeStartElement("test");

            char[] cbuf = new char[CDATA_TEXT.length() + 10];
            CDATA_TEXT.getChars(0, CDATA_TEXT.length(), cbuf, 3);
            w.writeCData(cbuf, 3, CDATA_TEXT.length());
            w.writeEndElement();
            w.writeEndDocument();
            w.close();
            
            // And then let's parse and verify it all:
            
            XMLStreamReader sr = constructNsStreamReader(strw.toString(), true);
            assertTokenType(START_DOCUMENT, sr.getEventType());
            assertTokenType(START_ELEMENT, sr.next());
            
            // Now, parsers are allowed to report CHARACTERS or CDATA
            int tt = sr.next();
            if (tt != CHARACTERS && tt != CDATA) {
                assertTokenType(CDATA, tt); // to cause failure
            }
            assertFalse(sr.isWhiteSpace());
            assertEquals(CDATA_TEXT, getAndVerifyText(sr));
            assertTokenType(END_ELEMENT, sr.next());
            assertTokenType(END_DOCUMENT, sr.next());
        }
    }

    /**
     * This test was inspired by a failing regression test: it required
     * long enough COMMENT content to trigger buffar boundary problems
     */
    @Test
    public void testLongerComment()
        throws XMLStreamException
    {
        doTestLonger(COMMENT, false, false, "UTF-8");
        doTestLonger(COMMENT, false, false, "ISO-8859-1");
        doTestLonger(COMMENT, false, false, "US-ASCII");
        doTestLonger(COMMENT, true, false, "UTF-8");
        doTestLonger(COMMENT, true, false, "ISO-8859-1");
        doTestLonger(COMMENT, true, false, "US-ASCII");
        doTestLonger(COMMENT, true, true, "UTF-8");
        doTestLonger(COMMENT, true, true, "ISO-8859-1");
        doTestLonger(COMMENT, true, true, "US-ASCII");
    }

    @Test
    public void testLongerPI()
        throws XMLStreamException
    {
        doTestLonger(PROCESSING_INSTRUCTION, false, false, "UTF-8");
        doTestLonger(PROCESSING_INSTRUCTION, false, false, "ISO-8859-1");
        doTestLonger(PROCESSING_INSTRUCTION, false, false, "US-ASCII");
        doTestLonger(PROCESSING_INSTRUCTION, true, false, "UTF-8");
        doTestLonger(PROCESSING_INSTRUCTION, true, false, "ISO-8859-1");
        doTestLonger(PROCESSING_INSTRUCTION, true, false, "US-ASCII");
        doTestLonger(PROCESSING_INSTRUCTION, true, true, "UTF-8");
        doTestLonger(PROCESSING_INSTRUCTION, true, true, "ISO-8859-1");
        doTestLonger(PROCESSING_INSTRUCTION, true, true, "US-ASCII");
    }

    @Test
    public void testCopy()
        throws XMLStreamException
    {
        final String XML =
            "<?xml version='1.0'?>\n"
            +"<!DOCTYPE root [  <!ENTITY foo 'value'> ]>\n"
            +"<root>\n"
            +"<!-- comment! --><?proc instr?>"
            +"Text: &amp; <leaf attr='xyz' xmlns:a='url:foo' a:xyz='1' />"
            +"<![CDATA[and <> there you have it!]]>"
            +"</root>"
            ;

        for (int i = 0; i < 2; ++i) {
            boolean ns = (i > 0);
            //boolean repairing = (i == 2);
            boolean repairing = (i == 1);
            XMLStreamReader2 sr = constructNsStreamReader(XML, ns);
            StringWriter strw = new StringWriter();
            XMLStreamWriter2 w;

            if (repairing) {
                w = getRepairingWriter(strw);
            } else {
                w = getNonRepairingWriter(strw, ns);
            }

            while (sr.hasNext()) {
                sr.next();
                w.copyEventFromReader(sr, false);
            }
            sr.close();
            w.close();
            String xmlOut = strw.toString();

            // And let's parse it to verify it's still well-formed...
            // (should also verify its accuracy...)
            sr = constructNsStreamReader(xmlOut, ns);
            streamThrough(sr);
        }
    }

    /**
     * Unit test for verifyin that writeRaw() works as expected.
     */
    @Test
    public void testRaw()
        throws XMLStreamException
    {
        String RAW2 = "<elem>foo&amp;bar</elem>";

        for (int i = 0; i < 3; ++i) {
            boolean ns = (i > 0);
            StringWriter strw = new StringWriter();
            XMLStreamWriter2 w = (i == 2) ? getRepairingWriter(strw)
                : getNonRepairingWriter(strw, ns);
            w.writeStartDocument();
            w.writeStartElement("test");
            w.writeAttribute("attr", "value");
            w.writeRaw("this or &apos;that&apos;");
            char[] cbuf = new char[RAW2.length() + 10];
            RAW2.getChars(0, RAW2.length(), cbuf, 3);
            w.writeRaw(cbuf, 3, RAW2.length());
            w.writeEndElement();
            w.writeEndDocument();
            w.close();
            
            // And then let's parse and verify it all:
            XMLStreamReader sr = constructNsStreamReader(strw.toString(), true);
            assertTokenType(START_DOCUMENT, sr.getEventType());
            assertTokenType(START_ELEMENT, sr.next());
            assertEquals("test", sr.getLocalName());
            assertEquals(1, sr.getAttributeCount());
            assertEquals("attr", sr.getAttributeLocalName(0));
            assertEquals("value", sr.getAttributeValue(0));
            assertTokenType(CHARACTERS, sr.next());
            assertEquals("this or 'that'", getAndVerifyText(sr));
            assertTokenType(START_ELEMENT, sr.next());
            assertEquals("elem", sr.getLocalName());
            assertTokenType(CHARACTERS, sr.next());
            assertEquals("foo&bar", getAndVerifyText(sr));
            assertTokenType(END_ELEMENT, sr.next());
            assertEquals("elem", sr.getLocalName());
            assertTokenType(END_ELEMENT, sr.next());
            assertEquals("test", sr.getLocalName());
            assertTokenType(END_DOCUMENT, sr.next());
        }
    }

    /*
    //////////////////////////////////////////////////////////
    // Then custom quoting/escaping writers
    //////////////////////////////////////////////////////////
     */

    /**
     * First a simplish testing of how exotic characters are escaped
     * in attribute values.
     */
    @Test
    public void testAttrValueWriterSimple()
        throws IOException, XMLStreamException
    {
        // Let's just ensure escaping is done for chars that need it
        //String IN = "Ok, lessee \u00A0; -- \t and this: \u0531.";
        String IN = "Ok, nbsp: \u00A0; and 'quotes' and \"doubles\" too; and multi-bytes too: [\u0531]";
        doTestAttrValueWriter("ISO-8859-1", IN);
        doTestAttrValueWriter("UTF-8", IN);
        doTestAttrValueWriter("US-ASCII", IN);
    }

    /**
     * And then bit more advanced test for things that need special
     * support for round-tripping
     */
    @Test
    public void testAttrValueWriterTabsEtc()
        throws IOException, XMLStreamException
    {
        String IN = "How about tabs: [\t] or cr+lf [\r\n]";
        doTestAttrValueWriter("ISO-8859-1", IN);
        doTestAttrValueWriter("UTF-8", IN);
        doTestAttrValueWriter("US-ASCII", IN);
    }

    /*
    //////////////////////////////////////////////////////////
    // Non-test methods:
    //////////////////////////////////////////////////////////
     */

    public XMLOutputFactory2 getFactory(boolean nsAware, boolean repairing)
        throws XMLStreamException
    {
        XMLOutputFactory2 f = getOutputFactory();
        f.setProperty(XMLStreamProperties.XSP_NAMESPACE_AWARE,
                      Boolean.valueOf(nsAware));
        f.setProperty(XMLOutputFactory.IS_REPAIRING_NAMESPACES,
                      Boolean.valueOf(repairing));
        return f;
    }

    private void doTestAttrValueWriter(String enc, String IN)
        throws IOException, XMLStreamException
    {
        // First, let's explicitly pass the encoding...
        XMLOutputFactory of = getFactory(false, false);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Writer w = new OutputStreamWriter(out, enc);
        /* 26-Mar-2008, tatus: Note: we may get legacy encoding
         *   names from here (like "ASCII" over "US-ASCII" etc).
         *  Additionally, should we count on output factory knowing
         *  how to find underlying encoding from OutputStreamWriter?
         *  Could (should?) explicitly pass encoding instead.
         */
        XMLStreamWriter sw = of.createXMLStreamWriter(w);

        // So shouldn't we do this?
        //XMLStreamWriter sw = of.createXMLStreamWriter(w, enc);
        
        sw.writeStartDocument(enc, "1.0");
        sw.writeStartElement("elem");
        sw.writeAttribute("attr", IN);
        sw.writeEndElement();
        sw.writeEndDocument();
        sw.close();
        w.close();
        
        // Can we parse it ok?
        XMLInputFactory ifact = getInputFactory();
        XMLStreamReader sr = ifact.createXMLStreamReader(new ByteArrayInputStream(out.toByteArray()), enc);

        // First, let's ensure we see the encoding:
        assertTokenType(START_DOCUMENT, sr.getEventType());
        assertEquals(enc, sr.getCharacterEncodingScheme());

        assertTokenType(START_ELEMENT, sr.next());
        assertEquals(1, sr.getAttributeCount());
        String attrValue = sr.getAttributeValue(0);
        if (!IN.equals(attrValue)) {
            failStrings("Incorrect writing/reading of attribute value (encoding '"+enc+"')",
                        IN, attrValue);
        }
        assertTokenType(END_ELEMENT, sr.next());
        assertTokenType(END_DOCUMENT, sr.next());
        sr.close();
    }

    public void doTestLonger(int type, boolean ns, boolean repair, String enc)
        throws XMLStreamException
    {
        final String TEXT =
" Table of types of doubts\n"
+"doubt: specific error or issue with the test case\n"
+"extension: uses an extension feature\n"
+"gray-area: the spec does not give enough precision to distinguish correct behavior on the indicated detail\n"
+"processor-specific: processors are required to provide a unique value (should be marked as \"manual\" compare in catalog)\n"
+"serial: processor has options regarding serialization (This doubt only used for detail issues, not general discretion about encoding.)"
            ;

        for (int i = 0; i < 2; ++i) {
            StringWriter strw = new StringWriter();
            XMLStreamWriter2 w;
            if (repair) {
                w = getRepairingWriter(strw, enc);
            } else {
                w = getNonRepairingWriter(strw, enc, ns);
            }
            w.writeStartDocument(enc, "1.0");
            if (type == COMMENT) {
                w.writeComment(TEXT);
            } else {
                w.writeProcessingInstruction("pi", TEXT);
            }
            w.writeEmptyElement("root");
            w.writeEndDocument();
            w.close();
            
            // And then let's parse and verify the contents:
            XMLStreamReader sr = constructNsStreamReader(strw.toString(), true);
            assertTokenType(START_DOCUMENT, sr.getEventType());
            
            if (type == COMMENT) {
                assertTokenType(COMMENT, sr.next());
                assertEquals(TEXT, getAndVerifyText(sr));
            } else {
                assertTokenType(PROCESSING_INSTRUCTION, sr.next());
                // PI data excludes leading space... need to trim
                assertEquals(TEXT.trim(), sr.getPIData().trim());
            }
            assertTokenType(START_ELEMENT, sr.next());
            assertTokenType(END_ELEMENT, sr.next());
            assertTokenType(END_DOCUMENT, sr.next());
            sr.close();
        }
    }

    /*
    //////////////////////////////////////////////////////////
    // Typed Access API output
    //////////////////////////////////////////////////////////
     */

    @Test
    public void testTypedScalarElements() throws Exception
    {
        for (String enc : WRITER_ENCODINGS) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            XMLStreamWriter2 w = getNonRepairingWriter(bos, enc, true);
            w.writeStartDocument(enc, "1.0");
            w.writeStartElement("root");
            w.writeStartElement("v");
            w.writeBoolean(true);
            w.writeEndElement();
            w.writeStartElement("v");
            w.writeInt(Integer.MIN_VALUE);
            w.writeEndElement();
            w.writeStartElement("v");
            w.writeLong(Long.MAX_VALUE);
            w.writeEndElement();
            w.writeStartElement("v");
            w.writeFloat(0.25f);
            w.writeEndElement();
            w.writeStartElement("v");
            w.writeDouble(-1.5);
            w.writeEndElement();
            w.writeStartElement("v");
            w.writeInteger(new BigInteger("123456789012345678901234567890"));
            w.writeEndElement();
            w.writeStartElement("v");
            w.writeDecimal(new BigDecimal("1234567890.0987654321"));
            w.writeEndElement();
            w.writeStartElement("v");
            w.writeQName(new QName("urn:x", "local", "p"));
            w.writeEndElement();
            w.writeStartElement("v");
            w.writeQName(new QName("local"));
            w.writeEndElement();
            w.writeEndElement();
            w.writeEndDocument();
            w.close();

            String[] exp = {
                "true", "-2147483648", "9223372036854775807", "0.25", "-1.5",
                "123456789012345678901234567890", "1234567890.0987654321",
                "p:local", "local"
            };
            XMLStreamReader2 sr = _typedReader(bos);
            assertTokenType(START_ELEMENT, sr.next());
            for (String value : exp) {
                assertTokenType(START_ELEMENT, sr.next());
                assertEquals(value, sr.getElementText(), "encoding " + enc);
            }
            assertTokenType(END_ELEMENT, sr.next());
            sr.close();
        }
    }

    @Test
    public void testTypedScalarAttributes() throws Exception
    {
        for (String enc : WRITER_ENCODINGS) {
            for (int i = 0; i < 2; ++i) {
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                XMLStreamWriter2 w = (XMLStreamWriter2) getFactory(true, i == 1)
                        .createXMLStreamWriter(bos, enc);
                w.writeStartDocument(enc, "1.0");
                w.writeStartElement("p", "root", "urn:p");
                if (i == 0) {
                    w.writeNamespace("p", "urn:p");
                }
                w.writeBooleanAttribute("", "", "bool", false);
                w.writeIntAttribute("p", "urn:p", "int", -42);
                w.writeLongAttribute(null, null, "long", Long.MIN_VALUE);
                w.writeFloatAttribute("", "", "float", 0.5f);
                w.writeDoubleAttribute("", "", "double", 2.25);
                w.writeIntegerAttribute("", "", "integer", BigInteger.TEN);
                w.writeDecimalAttribute("", "", "decimal", new BigDecimal("10.50"));
                w.writeQNameAttribute("", "", "qname", new QName("urn:p", "name", "p"));
                w.writeEndElement();
                w.writeEndDocument();
                w.close();

                XMLStreamReader2 sr = _typedReader(bos);
                assertTokenType(START_ELEMENT, sr.next());
                assertEquals("urn:p", sr.getNamespaceURI());
                assertEquals(1, sr.getNamespaceCount());
                assertEquals(8, sr.getAttributeCount());
                assertEquals("false", sr.getAttributeValue(null, "bool"));
                assertEquals("-42", sr.getAttributeValue("urn:p", "int"));
                assertEquals("-9223372036854775808", sr.getAttributeValue(null, "long"));
                assertEquals("0.5", sr.getAttributeValue(null, "float"));
                assertEquals("2.25", sr.getAttributeValue(null, "double"));
                assertEquals("10", sr.getAttributeValue(null, "integer"));
                assertEquals("10.50", sr.getAttributeValue(null, "decimal"));
                assertEquals("p:name", sr.getAttributeValue(null, "qname"));
                sr.close();
            }
        }
    }

    /**
     * Arrays are long enough not to fit in a single output buffer
     */
    @Test
    public void testTypedArrays() throws Exception
    {
        final int count = 3000;
        int[] ints = new int[count];
        long[] longs = new long[count];
        float[] floats = new float[count];
        double[] doubles = new double[count];
        byte[] binary = new byte[count * 4];
        for (int i = 0; i < count; ++i) {
            ints[i] = i * 31 - count;
            longs[i] = i * 10000000000L;
            floats[i] = i / 4.0f;
            doubles[i] = -i / 8.0;
        }
        for (int i = 0; i < binary.length; ++i) {
            binary[i] = (byte) i;
        }

        for (String enc : WRITER_ENCODINGS) {
            // First as element content
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            XMLStreamWriter2 w = getNonRepairingWriter(bos, enc, true);
            w.writeStartDocument(enc, "1.0");
            w.writeStartElement("root");
            w.writeStartElement("v");
            w.writeIntArray(ints, 0, count);
            w.writeEndElement();
            w.writeStartElement("v");
            w.writeLongArray(longs, 0, count);
            w.writeEndElement();
            w.writeStartElement("v");
            w.writeFloatArray(floats, 0, count);
            w.writeEndElement();
            w.writeStartElement("v");
            w.writeDoubleArray(doubles, 0, count);
            w.writeEndElement();
            w.writeStartElement("v");
            w.writeBinary(binary, 0, binary.length);
            w.writeEndElement();
            w.writeStartElement("v");
            w.writeIntArray(ints, 10, 2); // and also just a segment
            w.writeEndElement();
            w.writeEndElement();
            w.writeEndDocument();
            w.close();

            XMLStreamReader2 sr = _typedReader(bos);
            assertTokenType(START_ELEMENT, sr.next());
            String[] tokens = _nextTokens(sr, count);
            for (int i = 0; i < count; ++i) {
                assertEquals(ints[i], Integer.parseInt(tokens[i]));
            }
            tokens = _nextTokens(sr, count);
            for (int i = 0; i < count; ++i) {
                assertEquals(longs[i], Long.parseLong(tokens[i]));
            }
            tokens = _nextTokens(sr, count);
            for (int i = 0; i < count; ++i) {
                assertEquals(floats[i], Float.parseFloat(tokens[i]));
            }
            tokens = _nextTokens(sr, count);
            for (int i = 0; i < count; ++i) {
                assertEquals(doubles[i], Double.parseDouble(tokens[i]));
            }
            assertTokenType(START_ELEMENT, sr.next());
            assertArrayEquals(binary, sr.getElementAsBinary());
            tokens = _nextTokens(sr, 2);
            assertEquals(ints[10], Integer.parseInt(tokens[0]));
            assertEquals(ints[11], Integer.parseInt(tokens[1]));
            sr.close();

            // And then as attributes
            bos = new ByteArrayOutputStream();
            w = getNonRepairingWriter(bos, enc, true);
            w.writeStartDocument(enc, "1.0");
            w.writeStartElement("root");
            w.writeIntArrayAttribute("", "", "ints", ints);
            w.writeLongArrayAttribute("", "", "longs", longs);
            w.writeFloatArrayAttribute("", "", "floats", floats);
            w.writeDoubleArrayAttribute("", "", "doubles", doubles);
            w.writeBinaryAttribute("", "", "binary", binary);
            w.writeEndElement();
            w.writeEndDocument();
            w.close();

            sr = _typedReader(bos);
            assertTokenType(START_ELEMENT, sr.next());
            assertEquals(5, sr.getAttributeCount());
            assertArrayEquals(ints, sr.getAttributeAsIntArray(0));
            assertArrayEquals(longs, sr.getAttributeAsLongArray(1));
            assertArrayEquals(floats, sr.getAttributeAsFloatArray(2));
            assertArrayEquals(doubles, sr.getAttributeAsDoubleArray(3));
            assertArrayEquals(binary, sr.getAttributeAsBinary(4));
            sr.close();
        }
    }

    /*
    //////////////////////////////////////////////////////////
    // DTD, entity output
    //////////////////////////////////////////////////////////
     */

    @Test
    public void testStructuredDTD() throws Exception
    {
        final String SUBSET = "<!ELEMENT root ANY>";
        // long enough not to fit in output buffers
        StringBuilder sb = new StringBuilder(SUBSET);
        while (sb.length() < 20000) {
            sb.append("<!ELEMENT leaf").append(sb.length()).append(" EMPTY>");
        }

        for (String subset : new String[] { null, SUBSET, sb.toString() }) {
            _testStructuredDTD("root", null, null, subset);
            _testStructuredDTD("root", "http://example.com/root.dtd", null, subset);
            _testStructuredDTD("root", "http://example.com/root.dtd", "-//Example//Root", subset);
            _testStructuredDTD("p:root", "http://example.com/root.dtd", null, subset);
        }
    }

    @Test
    public void testQuotesInDTDIds() throws Exception
    {
        for (String enc : WRITER_ENCODINGS) {
            for (String pubId : new String[] { null, "it's public" }) {
                final String start = (pubId == null) ? "<!DOCTYPE root SYSTEM "
                        : "<!DOCTYPE root PUBLIC \"it's public\" ";
                assertEquals(start + "'a\"b'><root/>", _writeDTD(enc, "a\"b", pubId));
                assertEquals(start + "\"a'b\"><root/>", _writeDTD(enc, "a'b", pubId));
            }
            // No way to quote if both are included; and double quote never legal in public id
            verifyException(assertThrows(XMLStreamException.class,
                    () -> _writeDTD(enc, "a'b\"c", null)), "system identifier");
            verifyException(assertThrows(XMLStreamException.class,
                    () -> _writeDTD(enc, "sys", "a\"b")), "public identifier");
        }

        // and verify that it can be parsed, too
        XMLStreamReader2 sr = constructNsStreamReader(_writeDTD("UTF-8", "a\"b", null), true);
        assertTokenType(DTD, sr.next());
        assertEquals("a\"b", sr.getDTDInfo().getDTDSystemId());
        sr.close();
    }

    @Test
    public void testRetryAfterRejectedDTD() throws Exception
    {
        for (String enc : WRITER_ENCODINGS) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            XMLStreamWriter2 w = getNonRepairingWriter(bos, enc, true);
            verifyException(assertThrows(XMLStreamException.class,
                    () -> w.writeDTD("root", "a'b\"c", null, null)), "system identifier");
            w.writeDTD("root", "abc", null, null);
            // but only one may be output
            verifyException(assertThrows(XMLStreamException.class,
                    () -> w.writeDTD("root", "abc", null, null)), "multiple DOCTYPE");
            w.writeEmptyElement("root");
            w.close();
            assertEquals("<!DOCTYPE root SYSTEM \"abc\"><root/>", bos.toString(enc));
        }
    }

    private String _writeDTD(String enc, String sysId, String pubId) throws Exception
    {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        XMLStreamWriter2 w = getNonRepairingWriter(bos, enc, true);
        w.writeDTD("root", sysId, pubId, null);
        w.writeEmptyElement("root");
        w.close();
        return bos.toString(enc);
    }

    private void _testStructuredDTD(String root, String sysId, String pubId, String subset)
        throws Exception
    {
        String exp = "<!DOCTYPE " + root;
        if (pubId != null) {
            exp += " PUBLIC \"" + pubId + "\" \"" + sysId + "\"";
        } else if (sysId != null) {
            exp += " SYSTEM \"" + sysId + "\"";
        }
        if (subset != null) {
            exp += " [" + subset + "]";
        }
        exp += "><root/>";

        for (String enc : WRITER_ENCODINGS) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            XMLStreamWriter2 w = getNonRepairingWriter(bos, enc, true);
            w.writeDTD(root, sysId, pubId, subset);
            w.writeEmptyElement("root");
            w.writeEndDocument();
            w.close();
            assertEquals(exp, bos.toString(enc));
        }

        // and verify that it can be parsed, too
        XMLStreamReader2 sr = constructNsStreamReader(exp, true);
        assertTokenType(DTD, sr.next());
        DTDInfo info = sr.getDTDInfo();
        assertEquals(root, info.getDTDRootName());
        assertEquals(sysId, info.getDTDSystemId());
        assertEquals(pubId, info.getDTDPublicId());
        assertTokenType(START_ELEMENT, sr.next());
        sr.close();
    }

    @Test
    public void testEntityRefAndStandalone() throws Exception
    {
        for (String enc : WRITER_ENCODINGS) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            XMLStreamWriter2 w = getNonRepairingWriter(bos, enc, true);
            w.writeStartDocument("1.0", enc, true);
            w.writeStartElement("root");
            w.writeEntityRef("amp");
            w.writeProcessingInstruction("target");
            w.writeEndElement();
            w.writeEndDocument();
            w.close();

            assertEquals("<?xml version='1.0' encoding='" + enc + "' standalone='yes'?>"
                    + "<root>&amp;<?target?></root>", bos.toString(enc));
        }
    }

    /*
    //////////////////////////////////////////////////////////
    // Structural and content checks
    //////////////////////////////////////////////////////////
     */

    private interface WriterAction {
        void apply(XMLStreamWriter2 w) throws XMLStreamException;
    }

    @Test
    public void testInvalidStructure() throws Exception
    {
        _verifyFailure("CDATA", w -> w.writeCData("x"));
        _verifyFailure("entity reference", w -> w.writeEntityRef("amp"));
        _verifyFailure("No open start element", w -> w.writeEndElement());
        _verifyFailure("root", w -> w.close());
        _verifyFailure("version", w -> w.writeStartDocument("UTF-8", "3.0"));
        _verifyFailure("attribute", w -> w.writeAttribute("a", "b"));
        _verifyFailure("attribute", w -> w.writeIntAttribute("", "", "a", 1));
        _verifyFailure("XML declaration", w -> {
            w.writeComment("comment");
            w.writeStartDocument();
        });
        _verifyFailure("multiple DOCTYPE", w -> {
            w.writeDTD("<!DOCTYPE root>");
            w.writeDTD("<!DOCTYPE root>");
        });
        _verifyFailure("not in prolog", w -> {
            w.writeStartElement("root");
            w.writeDTD("root", null, null, null);
        });
        _verifyFailure("root", w -> {
            w.writeStartElement("root");
            w.writeEndElement();
            w.writeStartElement("root2");
        });
        // Also when root is an explicit empty element, still open
        _verifyFailure("root", w -> {
            w.writeEmptyElement("root");
            w.writeStartElement("root2");
        });
        _verifyFailure("root", w -> {
            w.writeEmptyElement("root");
            w.writeEmptyElement("", "root2", "");
        });
    }

    @Test
    public void testInvalidPIContent() throws Exception
    {
        _verifyFailure("processing instruction", w -> w.writeProcessingInstruction("pi", "a?>b"));
    }

    @Test
    public void testFullEndElement() throws Exception
    {
        for (int i = 0; i < 2; ++i) {
            StringWriter strw = new StringWriter();
            XMLStreamWriter2 w = (XMLStreamWriter2) getFactory(true, i == 1)
                    .createXMLStreamWriter(strw);
            w.writeStartElement("root");
            w.writeStartElement("a");
            w.writeAttribute("x", "1");
            w.writeFullEndElement();
            w.writeStartElement("b");
            w.writeCharacters("text");
            w.writeFullEndElement();
            w.writeStartElement("c");
            w.writeEndElement(); // regular one may use empty element
            w.writeStartElement("d");
            w.writeEmptyElement("e");
            w.writeFullEndElement(); // closes "d", not "e"
            w.writeFullEndElement();
            w.writeEndDocument();
            w.close();
            assertEquals("<root><a x=\"1\"></a><b>text</b><c/><d><e/></d></root>",
                    strw.toString());
        }
    }

    /**
     * Values of other attributes must not affect decoding
     */
    @Test
    public void testMultipleBinaryAttributes() throws Exception
    {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        XMLStreamWriter2 w = getNonRepairingWriter(bos, "UTF-8", true);
        w.writeStartElement("root");
        for (int i = 0; i < 4; ++i) {
            w.writeBinaryAttribute("", "", "attr" + i, _binary(i));
        }
        w.writeEndElement();
        w.close();

        XMLStreamReader2 sr = _typedReader(bos);
        assertTokenType(START_ELEMENT, sr.next());
        for (int i = 0; i < 4; ++i) {
            assertArrayEquals(_binary(i), sr.getAttributeAsBinary(i));
        }
        sr.close();
    }

    private byte[] _binary(int index)
    {
        // multiples of 3, so that there is no padding to indicate the end
        byte[] data = new byte[3 * (index + 1)];
        for (int i = 0; i < data.length; ++i) {
            data[i] = (byte) (index * 16 + i);
        }
        return data;
    }

    private void _verifyFailure(String msg, WriterAction action) throws Exception
    {
        for (int i = 0; i < 2; ++i) {
            XMLStreamWriter2 byteWriter = (XMLStreamWriter2) getFactory(true, i == 1)
                    .createXMLStreamWriter(new ByteArrayOutputStream(), "UTF-8");
            XMLStreamWriter2 charWriter = (XMLStreamWriter2) getFactory(true, i == 1)
                    .createXMLStreamWriter(new StringWriter());
            verifyException(assertThrows(XMLStreamException.class,
                    () -> action.apply(byteWriter)), msg);
            verifyException(assertThrows(XMLStreamException.class,
                    () -> action.apply(charWriter)), msg);
        }
    }

    private XMLStreamReader2 _typedReader(ByteArrayOutputStream bos) throws XMLStreamException {
        return constructNsStreamReader(new ByteArrayInputStream(bos.toByteArray()), true);
    }

    private String[] _nextTokens(XMLStreamReader2 sr, int expCount) throws XMLStreamException
    {
        assertTokenType(START_ELEMENT, sr.next());
        String[] tokens = sr.getElementText().trim().split("\\s+");
        assertEquals(expCount, tokens.length);
        return tokens;
    }
}

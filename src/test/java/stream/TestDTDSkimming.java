package stream;

import java.io.*;

import javax.xml.stream.XMLStreamException;

import org.codehaus.stax2.XMLInputFactory2;
import org.codehaus.stax2.XMLStreamReader2;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class TestDTDSkimming extends base.BaseTestCase
{
    @Test
    public void testSimple() throws Exception
    {
        _doTestSimple(null, false);
        _doTestSimple(null, true);
        _doTestSimple("UTF-8", false);
        _doTestSimple("UTF-8", true);
    }

    @Test
    public void testInvalidDup() throws Exception
    {
        _doTestInvalidDup(null, false);
        _doTestInvalidDup(null, true);
        _doTestInvalidDup("UTF-8", false);
        _doTestInvalidDup("UTF-8", true);
    }

    // [aalto-xml#47]
    @Test
    public void testDtdIssue47() throws Exception
    {
        final String DOC = "<?xml version=\"1.0\" encoding=\"US-ASCII\"?>\n" + 
                "<!DOCTYPE issue-xml PUBLIC \"-//Atypon//DTD Atypon JATS Journal Archiving and Interchange Issue XML\" \"Atypon-Issue-Xml.dtd\">\n" + 
                "<issue-xml>\n" + 
                "</issue-xml>";
        XMLStreamReader2 sr = createReader(DOC, "UTF-8");
        assertTokenType(START_DOCUMENT, sr.getEventType());
        int t = sr.next();
        assertTokenType(DTD, t);
        assertEquals("issue-xml", sr.getPrefixedName());
        assertEquals("", sr.getText());
        assertTokenType(START_ELEMENT, sr.next());
        assertEquals("issue-xml", sr.getLocalName());
        assertTokenType(CHARACTERS, sr.next());
        assertEquals("\n", sr.getText());
        assertTokenType(END_ELEMENT, sr.next());
        assertEquals("issue-xml", sr.getLocalName());
        assertTokenType(END_DOCUMENT, sr.next());
        sr.close();

    }

    // [aalto-xml#139]
    @Test
    public void testDtdCommentWithQuotesIssue139() throws Exception
    {
        final String[] subsets = new String[] {
                "\n  <!-- doesn't -->\n",
                "\n  <!-- \"unclosed double quote -->\n",
                "\n  <!-- a > b ] 'single' \"double\" -->\n",
                "\n  <!-- doesn't -->\n  <!ENTITY foo \"<!-- not a comment\">\n  <!-- \"another' -->\n"
        };
        for (String subset : subsets) {
            _doTestInternalSubset(null, false, subset);
            _doTestInternalSubset(null, true, subset);
            _doTestInternalSubset("UTF-8", false, subset);
            _doTestInternalSubset("UTF-8", true, subset);
        }
    }

    // Like comments, processing instructions may contain quotes and markup delimiters
    @Test
    public void testDtdProcessingInstructions() throws Exception
    {
        final String[] subsets = new String[] {
                "<?pi doesn't?>",
                "\n  <?pi \"unclosed double quote ?>\n",
                "\n  <?pi a > b ] 'single' \"double\" ]> ? ??>\n",
                "<?pi?><?pi ?><?pi <!-- ?><!-- <?pi ' -->",
                "<?pi \u00E9\u4567\uD83D\uDE00 '?><!ENTITY foo \"<?not 'a pi\">\n<?pi another'?>\n"
        };
        for (String subset : subsets) {
            _doTestInternalSubsetAll(subset);
        }
    }

    // Input buffer is 4000 bytes/chars by default: ensure all parts get split
    @Test
    public void testDtdProcessingInstructionAtBufferBoundary() throws Exception
    {
        final StringBuilder padding = new StringBuilder();
        while (padding.length() < 3900) {
            padding.append(' ');
        }
        for (int i = 0; i < 100; ++i) {
            _doTestInternalSubsetAll(padding + "<?pi ]> ' ??><!ELEMENT root ANY><?pi \"?>");
            padding.append(' ');
        }
    }

    /*
    /**********************************************************************
    /* Helper methods
    /**********************************************************************
     */

    private void _doTestInternalSubsetAll(String subset) throws IOException, XMLStreamException
    {
        _doTestInternalSubset(null, false, subset);
        _doTestInternalSubset(null, true, subset);
        _doTestInternalSubset("UTF-8", false, subset);
        _doTestInternalSubset("UTF-8", true, subset);
    }

    private void _doTestInternalSubset(String encoding, boolean skip, String internalSubset)
        throws IOException, XMLStreamException
    {
        String DOC = "<?xml version='1.0'?><!DOCTYPE root [" + internalSubset + "]> <root />";
        XMLStreamReader2 sr = createReader(DOC, encoding);
        assertTokenType(START_DOCUMENT, sr.getEventType());
        assertTokenType(DTD, sr.next());
        if (!skip) {
            assertEquals("root", sr.getPrefixedName());
            assertEquals(internalSubset, sr.getText());
        }
        assertTokenType(START_ELEMENT, sr.next());
        assertEquals("root", sr.getLocalName());
        assertTokenType(END_ELEMENT, sr.next());
        assertEquals("root", sr.getLocalName());
        assertTokenType(END_DOCUMENT, sr.next());
        sr.close();
    }

    private void _doTestSimple(String encoding, boolean skip)
        throws IOException, XMLStreamException
    {
        _doTestInternalSubset(encoding, skip, "<!--test-->");
    }

    private void _doTestInvalidDup(String encoding, boolean skip)
        throws IOException, XMLStreamException
    {
        String DOC = "<?xml version='1.0'?><!DOCTYPE root>  <!DOCTYPE root>";
        XMLStreamReader2 sr = createReader(DOC, encoding);
        assertTokenType(START_DOCUMENT, sr.getEventType());
        int t = sr.next();
        assertTokenType(DTD, t);
        if (!skip) {
            assertEquals("root", sr.getPrefixedName());
            sr.getText(); // just to force its parsing
        }
        // But second one should fail
        try {
            t = sr.next(); // to get second DTD
            fail("Should fail on invalid DOCTYPE declaration: instead got "+t);
        } catch (XMLStreamException e) {
            verifyException(e, "Duplicate DOCTYPE declaration");
        }
        sr.close();
    }
    
    private XMLStreamReader2 createReader(String content, String enc)
        throws IOException, XMLStreamException
    {
        // Let's ensure it's a new factory, to minimize caching probs
        XMLInputFactory2 f = newInputFactory();
        if (enc == null) { // reader-based
            return (XMLStreamReader2) f.createXMLStreamReader(new StringReader(content));
        }
        // nope, byte based
        byte[] data = content.getBytes(enc);
        return (XMLStreamReader2) f.createXMLStreamReader(new ByteArrayInputStream(data));
    }
}

package async;

import javax.xml.stream.XMLStreamException;

import org.junit.jupiter.api.Test;

import com.fasterxml.aalto.AsyncXMLStreamReader;

import static com.fasterxml.aalto.AsyncXMLStreamReader.EVENT_INCOMPLETE;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for contract between input feeder, reader and caller.
 */
public class AsyncFeederTest extends AsyncChunkedTestBase
{
    private final static byte[] DOC = utf8("--<root>text</root>--");

    @Test
    public void testFeedingLifecycle() throws Exception
    {
        for (boolean useBuffer : new boolean[] { false, true }) {
            AsyncXMLStreamReader<?> sr = createReader(useBuffer, Mode.READ);
            assertTrue(sr.getInputFeeder().needMoreInput());
            assertTokenType(EVENT_INCOMPLETE, sr.next());

            // Only specified part of input is to be used
            feed(sr, DOC, 2, DOC.length-4);
            assertFalse(sr.getInputFeeder().needMoreInput());
            assertTokenType(START_DOCUMENT, sr.next());
            assertTokenType(START_ELEMENT, sr.next());

            // Can not feed more until existing content consumed; but may proceed after failure
            XMLStreamException e = assertThrows(XMLStreamException.class, () -> feed(sr, DOC, 0, 1));
            verifyException(e, "unread bytes");

            assertTokenType(CHARACTERS, sr.next());
            assertEquals("text", sr.getText());
            assertTokenType(END_ELEMENT, sr.next());
            assertTokenType(EVENT_INCOMPLETE, sr.next());
            assertTrue(sr.getInputFeeder().needMoreInput());

            // Empty chunks are fine
            feed(sr, DOC, 0, 0);
            assertTokenType(EVENT_INCOMPLETE, sr.next());

            sr.getInputFeeder().endOfInput();
            assertFalse(sr.getInputFeeder().needMoreInput());
            e = assertThrows(XMLStreamException.class, () -> feed(sr, DOC, 0, 1));
            verifyException(e, "Already closed");
            assertTokenType(END_DOCUMENT, sr.next());
            sr.close();
        }
    }

    @Test
    public void testFeedAfterClose() throws Exception
    {
        for (boolean useBuffer : new boolean[] { false, true }) {
            AsyncXMLStreamReader<?> sr = createReader(useBuffer, Mode.READ);
            sr.closeCompletely();
            assertFalse(sr.getInputFeeder().needMoreInput());
            XMLStreamException e = assertThrows(XMLStreamException.class, () -> feed(sr, DOC, 2, 1));
            verifyException(e, "Already closed");
        }
    }

    // Start locations of events are not (yet) reliable, nor is counting of lines in prolog:
    // see `failing.AsyncLocationFailingTest`
    @Test
    public void testLineCountInTree() throws Exception
    {
        for (String lf : new String[] { "\n", "\r", "\r\n" }) {
            verifyLineCount("<root%xmlns='%u%'%a%=%'%b%'%>%text%<leaf%/>%<![CDATA[%a%]]>%<!--%a%-->%</root%>", lf);
        }
    }

    @Test
    public void testXmlDeclarationInfo() throws Exception
    {
        verifyDeclaration("<?xml version='1.0'?>", "1.0", null, false, false);
        verifyDeclaration("<?xml version='1.1' encoding='UTF-8'?>", "1.1", "UTF-8", false, false);
        verifyDeclaration("<?xml version='1.0' standalone='no'?>", "1.0", null, true, false);
        verifyDeclaration("<?xml\r\nversion\r=\r\n'1.0'\rencoding\n=\r'US-ASCII'\r\nstandalone\r=\r'yes'\r?>",
                "1.0", "US-ASCII", true, true);
    }

    private void verifyDeclaration(String decl, String version, String encoding,
            boolean standaloneSet, boolean standalone) throws Exception
    {
        final byte[] doc = utf8(decl+"<root/>");
        forAll(ALL_MODES, (chunkSize, useBuffer, mode) -> {
            final AsyncXMLStreamReader<?> sr = createReader(useBuffer, mode);
            int offset = 0;
            while (sr.next() != START_DOCUMENT) {
                int len = Math.min(chunkSize, doc.length - offset);
                assertTrue(len > 0);
                feed(sr, doc, offset, len);
                offset += len;
            }
            final String desc = "chunk size: "+chunkSize+", buffer: "+useBuffer+", declaration: "+decl;
            assertEquals(version, sr.getVersion(), desc);
            assertEquals(encoding, sr.getCharacterEncodingScheme(), desc);
            assertEquals(standaloneSet, sr.standaloneSet(), desc);
            assertEquals(standalone, sr.isStandalone(), desc);
        });
    }
}

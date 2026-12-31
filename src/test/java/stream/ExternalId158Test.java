package stream;

import java.io.ByteArrayInputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;

import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.codehaus.stax2.DTDInfo;
import org.codehaus.stax2.XMLStreamReader2;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests for [aalto-xml#158]: handling of public and system ids of DOCTYPE by blocking
 * parsers. See {@code AsyncChunkedDocsTest} for those of async parser.
 */
public class ExternalId158Test extends base.BaseTestCase
{
    // Longer than initial name buffer (60 characters)
    private final static String LONG_ID =
            "http://example.com/0123456789/0123456789/0123456789/0123456789/0123456789/root.dtd";

    private final static String[] NON_ASCII_IDS = { "\u00E9.dtd", "\u4567.dtd", "\uD83D\uDE00.dtd" };

    // // // Long ids: start used to be lost when buffer was grown

    @Test
    public void testLongSystemIdFromBytes() throws Exception {
        _verifySystemId(_bytesReader(_systemDoc(LONG_ID)), LONG_ID);
    }

    @Test
    public void testLongSystemIdFromReader() throws Exception {
        _verifySystemId(_charReader(_systemDoc(LONG_ID)), LONG_ID);
    }

    @Test
    public void testLongPublicIdFromBytes() throws Exception {
        _verifyPublicId(_bytesReader(_publicDoc(LONG_ID)), LONG_ID);
    }

    @Test
    public void testLongPublicIdFromReader() throws Exception {
        _verifyPublicId(_charReader(_publicDoc(LONG_ID)), LONG_ID);
    }

    // Spaces (public id) and surrogate pairs (system id) have separate handling for growing
    // the buffer: only used if they are exactly at the end of it

    @Test
    public void testSpaceAtBufferEndFromBytes() throws Exception {
        for (int len = 55; len <= 65; ++len) {
            final String id = _prefix(len) + " x";
            _verifyPublicId(_bytesReader(_publicDoc(id)), id);
        }
    }

    @Test
    public void testSpaceAtBufferEndFromReader() throws Exception {
        for (int len = 55; len <= 65; ++len) {
            final String id = _prefix(len) + " x";
            _verifyPublicId(_charReader(_publicDoc(id)), id);
        }
    }

    @Test
    public void testSurrogatePairAtBufferEndFromBytes() throws Exception {
        for (int len = 55; len <= 65; ++len) {
            final String id = _prefix(len) + "\uD83D\uDE00.dtd";
            _verifySystemId(_bytesReader(_systemDoc(id)), id);
        }
    }

    @Test
    public void testSurrogatePairAtBufferEndFromReader() throws Exception {
        for (int len = 55; len <= 65; ++len) {
            final String id = _prefix(len) + "\uD83D\uDE00.dtd";
            _verifySystemId(_charReader(_systemDoc(id)), id);
        }
    }

    // // // Non-ASCII characters

    // Used to fail with ArrayIndexOutOfBoundsException for characters above 0xFF
    @Test
    public void testNonAsciiSystemIdFromReader() throws Exception {
        for (String id : NON_ASCII_IDS) {
            _verifySystemId(_charReader(_systemDoc(id)), id);
        }
    }

    @Test
    public void testNonAsciiSystemIdFromBytes() throws Exception {
        for (String id : NON_ASCII_IDS) {
            _verifySystemId(_bytesReader(_systemDoc(id)), id);
        }
    }

    @Test
    public void testInvalidSystemIdFromReader() throws Exception {
        for (String id : new String[] { "a\uD83Db", "a\uFFFEb" }) {
            final XMLStreamReader sr = _charReader(_systemDoc(id));
            assertThrows(XMLStreamException.class, () -> sr.next());
        }
    }

    // // // Helper methods

    private String _prefix(int len) {
        final StringBuilder sb = new StringBuilder();
        while (sb.length() < len) {
            sb.append((char) ('a' + sb.length() % 26));
        }
        return sb.toString();
    }

    private String _systemDoc(String id) {
        return "<!DOCTYPE root SYSTEM '"+id+"'><root/>";
    }

    private String _publicDoc(String id) {
        return "<!DOCTYPE root PUBLIC '"+id+"' 'root.dtd'><root/>";
    }

    private XMLStreamReader _charReader(String xml) throws Exception {
        return newInputFactory().createXMLStreamReader(new StringReader(xml));
    }

    private XMLStreamReader _bytesReader(String xml) throws Exception {
        return newInputFactory().createXMLStreamReader(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }

    private void _verifySystemId(XMLStreamReader sr, String systemId) throws Exception {
        _verify(sr, null, systemId);
    }

    private void _verifyPublicId(XMLStreamReader sr, String publicId) throws Exception {
        _verify(sr, publicId, "root.dtd");
    }

    private void _verify(XMLStreamReader sr, String publicId, String systemId) throws Exception
    {
        assertTokenType(DTD, sr.next());
        final DTDInfo info = ((XMLStreamReader2) sr).getDTDInfo();
        assertEquals(publicId, info.getDTDPublicId());
        assertEquals(systemId, info.getDTDSystemId());
        // NOTE: not closed, to avoid recycling buffers that have grown
    }
}

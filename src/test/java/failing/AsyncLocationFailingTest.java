package failing;

import java.io.ByteArrayInputStream;
import java.util.Arrays;

import javax.xml.stream.Location;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.junit.jupiter.api.Test;

import com.fasterxml.aalto.AsyncXMLStreamReader;
import com.fasterxml.aalto.stax.InputFactoryImpl;

import async.AsyncChunkedTestBase;

import static com.fasterxml.aalto.AsyncXMLStreamReader.EVENT_INCOMPLETE;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Reproducers for locations async parser reports.
 */
public class AsyncLocationFailingTest extends AsyncChunkedTestBase
{
    private final static byte[] DOC = utf8("<root>\n<a/>\r\n <b\n/>\r<c/><!--\n--><d/></root>");

    // Each chunk at the start of its own array/buffer: location usually off by one or more characters,
    // or even lines (if preceded by, say, comment that contains a linefeed)
    @Test
    public void testLocations() throws Exception {
        verifyLocations(false);
    }

    // Chunks being slices of a bigger array/buffer: start offset of the slice gets counted twice
    @Test
    public void testLocationsWithStartOffset() throws Exception {
        verifyLocations(true);
    }

    // Linefeed not counted if it is the (first) white space character after another token
    @Test
    public void testLineCountInProlog() throws Exception
    {
        verifyLineCount("<?xml version='1.0'?>%<root/>", "\n");
    }

    @Test
    public void testLineCountInDoctype() throws Exception
    {
        verifyLineCount("<!DOCTYPE%root%SYSTEM%'sys'><root/>", "\n");
    }

    // Linefeed counted twice if split between chunks
    @Test
    public void testSplitLinefeedInProcessingInstruction() throws Exception
    {
        verifyLineCount("<?target %data?><root/>", "\r\n");
    }

    private void verifyLocations(boolean slices) throws Exception
    {
        final StringBuilder exp = new StringBuilder();
        final XMLStreamReader blocking = new InputFactoryImpl().createXMLStreamReader(new ByteArrayInputStream(DOC));
        while (blocking.hasNext()) {
            if (blocking.next() == START_ELEMENT) {
                appendLocation(exp, blocking);
            }
        }
        assertEquals("root@1:1:0 a@2:1:7 b@3:2:14 c@5:1:20 d@6:4:32 ", exp.toString());

        forAll(ALL_MODES, (chunkSize, useBuffer, mode) -> {
            final AsyncXMLStreamReader<?> sr = createReader(useBuffer, mode);
            final StringBuilder sb = new StringBuilder();
            int offset = 0;
            int type;

            while ((type = sr.next()) != END_DOCUMENT) {
                if (type == EVENT_INCOMPLETE) {
                    int len = Math.min(chunkSize, DOC.length - offset);
                    if (len == 0) {
                        sr.getInputFeeder().endOfInput();
                    } else if (slices) {
                        feed(sr, DOC, offset, len);
                    } else {
                        feed(sr, Arrays.copyOfRange(DOC, offset, offset+len), 0, len);
                    }
                    offset += len;
                } else if (type == START_ELEMENT) {
                    appendLocation(sb, sr);
                }
            }
            assertEquals(exp.toString(), sb.toString(),
                    "chunk size: "+chunkSize+", buffer: "+useBuffer+", mode: "+mode);
        });
    }

    private static void appendLocation(StringBuilder sb, XMLStreamReader sr) throws XMLStreamException
    {
        final Location loc = sr.getLocation();
        sb.append(sr.getLocalName()).append('@').append(loc.getLineNumber())
            .append(':').append(loc.getColumnNumber())
            .append(':').append(loc.getCharacterOffset()).append(' ');
    }
}

package stream;

import java.io.ByteArrayInputStream;
import java.io.StringReader;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;

import org.codehaus.stax2.XMLStreamReader2;

import org.junit.jupiter.api.Test;

import com.fasterxml.aalto.AsyncXMLStreamReader;
import com.fasterxml.aalto.stax.StreamReaderImpl;
import com.fasterxml.aalto.util.IllegalCharHandler.ReplacingIllegalCharHandler;

import async.AsyncChunkedTestBase;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests for [aalto-xml#159]: replacement character from {@code IllegalCharHandler}
 * must be used as is, must not affect line count, nor hide linefeed that follows it.
 */
public class IllegalCharHandler159Test extends AsyncChunkedTestBase
{
    // Invalid characters both within and at the start of text, as these are handled separately
    private final static String XML = "<!DOCTYPE root SYSTEM 'a\u0001b' [<!--c\u0001--><?d \u0001e?><!ENTITY f 'g\u0001'>]>"
            +"<root a='\u0001b' xmlns:ns='c\u0001'>d\u0001\ne<!--f\u0001\ng--><?p h\u0001i?>"
            +"<![CDATA[j\u0001\nk\u0001]]><b/>\u0001l</root>";

    private final static String EXP = "D[a*b|<!--c*--><?d *e?><!ENTITY f 'g*'>]"
            +"<*b|c*>d*\ne#[f*\ng]?[h*i]j*\nk*<></>*l</>";

    private final static int EXP_LINES = 4;

    private interface TokenSource {
        int next() throws XMLStreamException;
    }

    @Test
    public void testFromBytes() throws Exception {
        _testBlocking(true);
    }

    @Test
    public void testFromReader() throws Exception {
        _testBlocking(false);
    }

    @Test
    public void testAsync() throws Exception
    {
        final byte[] xml = utf8(XML);
        for (boolean skip : new boolean[] { false, true }) {
            forAll(READING, (chunkSize, useBuffer, mode) -> {
                final AsyncXMLStreamReader<?> sr = createReader(useBuffer, mode);
                final ChunkedInput input = new ChunkedInput(sr, xml, chunkSize);
                _verify(sr, input::nextToken, skip, desc(xml, chunkSize, useBuffer, mode)+", skip: "+skip);
            });
        }
    }

    private void _testBlocking(boolean useBytes) throws Exception
    {
        for (boolean coalesce : new boolean[] { false, true }) {
            for (boolean skip : new boolean[] { false, true }) {
                final XMLInputFactory f = newInputFactory();
                f.setProperty(XMLInputFactory.IS_COALESCING, coalesce);
                final XMLStreamReader2 sr = (XMLStreamReader2) (useBytes
                        ? f.createXMLStreamReader(new ByteArrayInputStream(utf8(XML)))
                        : f.createXMLStreamReader(new StringReader(XML)));
                _verify(sr, sr::next, skip, "coalesce: "+coalesce+", skip: "+skip);
            }
        }
    }

    private void _verify(XMLStreamReader2 sr, TokenSource tokens, boolean skip, String desc) throws Exception
    {
        // Can only be set via implementation class
        ((StreamReaderImpl) sr).getConfig().setIllegalCharHandler(new ReplacingIllegalCharHandler('*'));

        final StringBuilder sb = new StringBuilder();
        for (int type; (type = tokens.next()) != END_DOCUMENT; ) {
            if (skip) {
                continue;
            }
            switch (type) {
            case DTD:
                sb.append("D[").append(sr.getDTDInfo().getDTDSystemId()).append('|').append(sr.getText()).append(']');
                break;
            case START_ELEMENT:
                sb.append('<');
                if (sr.getAttributeCount() > 0) {
                    sb.append(sr.getAttributeValue(0)).append('|').append(sr.getNamespaceURI("ns"));
                }
                sb.append('>');
                break;
            case END_ELEMENT:
                sb.append("</>");
                break;
            case COMMENT:
                sb.append("#[").append(sr.getText()).append(']');
                break;
            case PROCESSING_INSTRUCTION:
                sb.append("?[").append(sr.getPIData()).append(']');
                break;
            case CHARACTERS:
            case CDATA:
                sb.append(sr.getText());
                break;
            default:
            }
        }
        if (!skip) {
            assertEquals(EXP, sb.toString(), desc);
        }
        assertEquals(EXP_LINES, sr.getLocationInfo().getCurrentLocation().getLineNumber(), desc);
    }
}

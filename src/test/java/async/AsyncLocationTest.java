package async;

import java.io.ByteArrayInputStream;
import java.util.Arrays;

import javax.xml.stream.Location;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.codehaus.stax2.XMLStreamReader2;
import org.junit.jupiter.api.Test;

import com.ctc.wstx.stax.WstxInputFactory;

import com.fasterxml.aalto.AsyncXMLStreamReader;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for locations async parser reports.
 */
public class AsyncLocationTest extends AsyncChunkedTestBase
{
    private final static String DOC = "<root>\n<a/>\r\n <b\n/>\r<c/><!--\n--><d/></root>";

    private final static String DOC_LOCATIONS = "root@1:1:0 a@2:1:7 b@3:2:14 c@5:1:20 d@6:4:32 ";

    private final static String[] LINEFEEDS = { "\n", "\r", "\r\n" };

    // Each chunk at the start of its own array/buffer
    @Test
    public void testLocations() throws Exception {
        verifyElementLocations(false);
    }

    // Chunks being slices of a bigger array/buffer
    @Test
    public void testLocationsWithStartOffset() throws Exception {
        verifyElementLocations(true);
    }

    @Test
    public void testLocationsInTree() throws Exception
    {
        verifySameAsBlocking("<root>%% text%% <a x='%'%y='1'%>%</a%>text<b/>% \u00e9\u20ac%<c/><![CDATA[%a%]]><c/>%x"
                +"<!-- %%a%-->\u20ac<?pi%a%?>%&amp;%&#65;<c/>&lt;a<d/>\uD83D\uDE00% <e/></root>");
    }

    // Blocking parser does not update location for entity after text, so needs to be separate
    @Test
    public void testLocationOfUnexpandedEntity() throws Exception
    {
        forAll(ALL_MODES, (chunkSize, useBuffer, mode) -> {
            final byte[] xml = utf8("<root>ab\ncd &unknown; x</root>");
            final AsyncXMLStreamReader<?> sr = createReader(useBuffer, mode);
            final ChunkedInput input = new ChunkedInput(sr, xml, chunkSize);
            while (input.nextToken() != ENTITY_REFERENCE) { }
            assertEquals("2:4:12 ", locationOf(sr), () -> desc(xml, chunkSize, useBuffer, mode));
        });
    }

    @Test
    public void testLocationsInPrologAndEpilog() throws Exception
    {
        final String tail = "% <!--%a-->%%<?pi%a%?>%<root>%</root>% % <!--a-->%<?pi?>%";
        verifySameAsWoodstox("<?xml version='1.0'?>"+tail);
        verifySameAsWoodstox("<?xml version='1.0'?>%<!DOCTYPE%root%SYSTEM%'sys'%[%<!--%a-->%<!ELEMENT root%ANY>%]%>"+tail);
        verifySameAsWoodstox("<?xml version='1.0'?>%<!DOCTYPE%root%PUBLIC%'pub'%'sys'%>"+tail);
        verifySameAsWoodstox("<?xml version='1.0'?>%<!DOCTYPE%root%>"+tail);
    }

    @Test
    public void testLocationsWithoutXmlDeclaration() throws Exception
    {
        verifySameAsWoodstox("<root/>");
        verifySameAsWoodstox("%<root/>%");
        verifySameAsWoodstox("<!--%a-->%<root/>");
        verifySameAsWoodstox("<?target%data?>%<root/>");
        verifySameAsWoodstox("<?target?>%<root/>");
        verifySameAsWoodstox("<!DOCTYPE root>%<root/>");
    }

    @Test
    public void testLineCountInProlog() throws Exception {
        verifyLineCounts("<?xml version='1.0'?>%<root/>");
        verifyLineCounts("<?xml%version%=%'1.0'%encoding%=%'UTF-8'%standalone%=%'yes'%?>%<root/>%");
    }

    @Test
    public void testLineCountInDoctype() throws Exception {
        verifyLineCounts("<!DOCTYPE%root%SYSTEM%'sys'><root/>");
        verifyLineCounts("<!DOCTYPE%root%PUBLIC%'pub'%'%s%%y%'%[%]%>%<root/>");
    }

    @Test
    public void testLineCountInProcessingInstruction() throws Exception {
        verifyLineCounts("<?target %data?><root/>");
        verifyLineCounts("<?target%% %data%?><root/>");
    }

    private void verifyLineCounts(String template) throws Exception
    {
        for (String linefeed : LINEFEEDS) {
            verifyLineCount(template, linefeed);
        }
    }

    private void verifyElementLocations(boolean slices) throws Exception
    {
        final byte[] xml = utf8(DOC);
        final XMLStreamReader blocking = newInputFactory().createXMLStreamReader(new ByteArrayInputStream(xml));
        assertEquals(DOC_LOCATIONS, elementLocations(blocking, blocking::next));

        forAll(ALL_MODES, (chunkSize, useBuffer, mode) -> {
            final AsyncXMLStreamReader<?> sr = createReader(useBuffer, mode);
            final ChunkedInput input = new ChunkedInput(sr, xml, chunkSize) {
                @Override
                protected void feedChunk(byte[] buf, int offset, int len) throws XMLStreamException
                {
                    if (slices) {
                        super.feedChunk(buf, offset, len);
                    } else {
                        super.feedChunk(Arrays.copyOfRange(buf, offset, offset+len), 0, len);
                    }
                }
            };
            assertEquals(DOC_LOCATIONS, elementLocations(sr, input::nextToken),
                    () -> desc(xml, chunkSize, useBuffer, mode));
        });
    }

    private static String elementLocations(XMLStreamReader sr, TokenSource tokens) throws XMLStreamException
    {
        final StringBuilder sb = new StringBuilder();
        int type;
        while ((type = tokens.next()) != END_DOCUMENT) {
            if (type == START_ELEMENT) {
                sb.append(sr.getLocalName()).append('@').append(locationOf(sr));
            }
        }
        return sb.toString();
    }

    /**
     * @param template Document with '%' in place of linefeeds
     */
    private void verifySameAsBlocking(String template) throws Exception {
        verifySameAs(newInputFactory(), template);
    }

    // Blocking parser includes preceding white space in events of prolog and epilog, Woodstox
    // does not. But can only be used with ASCII content (offsets are in characters, not bytes),
    // and misses some linefeeds within XML declaration and DOCTYPE ids
    private void verifySameAsWoodstox(String template) throws Exception
    {
        final XMLInputFactory f = new WstxInputFactory();
        f.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        verifySameAs(f, template);
    }

    private void verifySameAs(XMLInputFactory reference, String template) throws Exception
    {
        for (String lf : LINEFEEDS) {
            final byte[] xml = utf8(template.replace("%", lf));
            final XMLStreamReader2 refReader = (XMLStreamReader2) reference.createXMLStreamReader(new ByteArrayInputStream(xml));
            final String exp = allLocations(refReader, refReader::next);

            forAll(ALL_MODES, (chunkSize, useBuffer, mode) -> {
                final AsyncXMLStreamReader<?> sr = createReader(useBuffer, mode);
                final ChunkedInput input = new ChunkedInput(sr, xml, chunkSize);
                assertEquals(START_DOCUMENT, input.nextToken());
                assertEquals(exp, allLocations(sr, input::nextToken), () -> desc(xml, chunkSize, useBuffer, mode));
            });
        }
    }

    // Start of each event (for text, only of its first segment), as well as the end of document
    private static String allLocations(XMLStreamReader2 sr, TokenSource tokens) throws XMLStreamException
    {
        final StringBuilder sb = new StringBuilder();
        int prev = 0;
        int type;
        while ((type = tokens.next()) != END_DOCUMENT) {
            if (type == CDATA) { // reported as CHARACTERS in coalescing mode
                type = CHARACTERS;
            }
            if (type != CHARACTERS || prev != CHARACTERS) {
                sb.append(tokenTypeDesc(type)).append('@').append(locationOf(sr));
            }
            prev = type;
        }
        return sb.append("end@").append(toString(sr.getLocationInfo().getCurrentLocation())).toString();
    }

    private static String locationOf(XMLStreamReader sr) {
        return toString(sr.getLocation());
    }

    private static String toString(Location loc) {
        return loc.getLineNumber()+":"+loc.getColumnNumber()+":"+loc.getCharacterOffset()+" ";
    }
}

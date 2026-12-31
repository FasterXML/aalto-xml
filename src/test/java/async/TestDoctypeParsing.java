package async;

import javax.xml.stream.XMLStreamException;

//import async.AsyncTestBase.AsyncReaderWrapper;


import com.fasterxml.aalto.AsyncByteArrayFeeder;
import com.fasterxml.aalto.AsyncByteBufferFeeder;
import com.fasterxml.aalto.AsyncXMLInputFactory;
import com.fasterxml.aalto.AsyncXMLStreamReader;
import com.fasterxml.aalto.stax.InputFactoryImpl;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class TestDoctypeParsing extends AsyncTestBase
{
    @Test
    public void testSimplest() throws Exception
    {
        for (int spaces = 0; spaces < 3; ++spaces) {
            String SPC = spaces(spaces);
            _testSimplest(SPC, 1);
            _testSimplest(SPC, 2);
            _testSimplest(SPC, 3);
            _testSimplest(SPC, 5);
            _testSimplest(SPC, 11);
            _testSimplest(SPC, 1000);
        }
    }

    @Test
    public void testWithSystemId() throws Exception
    {
        for (int spaces = 0; spaces < 3; ++spaces) {
            String SPC = spaces(spaces);            
            _testWithIds(SPC, 1);
            _testWithIds(SPC, 2);
            _testWithIds(SPC, 3);
            _testWithIds(SPC, 6);
            _testWithIds(SPC, 900);
        }
    }

    @Test
    public void testWithPublicId() throws Exception
    {
        final String PUBLIC_ID = "-//W3C//DTD XHTML 1.0 Strict//EN";
        final String SYSTEM_ID = "http://www.w3.org/TR/xhtml1/DTD/xhtml1-strict.dtd";
        for (int spaces = 0; spaces < 3; ++spaces) {
            String SPC = spaces(spaces);
            _testWithIds(SPC, 1, PUBLIC_ID, SYSTEM_ID);
            _testWithIds(SPC, 2, PUBLIC_ID, SYSTEM_ID);
            _testWithIds(SPC, 3, PUBLIC_ID, SYSTEM_ID);
            _testWithIds(SPC, 6, PUBLIC_ID, SYSTEM_ID);
            _testWithIds(SPC, 900, PUBLIC_ID, SYSTEM_ID);
        }
    }

    @Test
    public void testParseFull() throws Exception
    {
        for (int spaces = 0; spaces < 3; ++spaces) {
            String SPC = spaces(spaces);
            _testFull(SPC, true, 1);
            _testFull(SPC, true, 2);
            _testFull(SPC, true, 3);
            _testFull(SPC, true, 6);
            _testFull(SPC, true, 900);
        }
    }

    @Test
    public void testSkipFull() throws Exception
    {
        for (int spaces = 0; spaces < 3; ++spaces) {
            String SPC = spaces(spaces);
            _testFull(SPC, false, 1);
            _testFull(SPC, false, 2);
            _testFull(SPC, false, 3);
            _testFull(SPC, false, 6);
            _testFull(SPC, false, 900);
        }
    }
    
    @Test
    public void testInvalidDup() throws Exception
    {
        for (int spaces = 0; spaces < 3; ++spaces) {
            String SPC = spaces(spaces);
            _testInvalidDup(SPC, 1);
            _testInvalidDup(SPC, 2);
            _testInvalidDup(SPC, 3);
            _testInvalidDup(SPC, 6);
            _testInvalidDup(SPC, 900);
        }
    }

    // [aalto-xml#145]
    @Test
    public void testCommentsInInternalSubset() throws Exception
    {
        final String[] subsets = new String[] {
                "<!-- fine -->",
                "<!---->",
                "<!-- doesn't -->",
                "<!-- \"unclosed double quote -->",
                "<!-- a > ] b -->",
                "<!-- a - b < c <! d <!- e -->",
                "<!-- doesn't --><!-- \"another' ]> -->",
                "\n<!-- doesn't -->\n<!ENTITY foo \"<!-- not ' a comment\">\n<!-- ] -->\n",
                "<!ELEMENT root (#PCDATA)><!-- ' --><!ATTLIST root a CDATA ']>'>",
                "<?pi data?><!-- ' -->%pe;<!-- \" -->",
                "<!-- it's \u00A7 \u4567 \uD83D\uDE00 ] --><!ENTITY x '\u00A7\u4567\uD83D\uDE00'>"
        };
        for (String subset : subsets) {
            _testInternalSubset(subset, subset);
        }
    }

    // [aalto-xml#145]: PIs may contain same characters as comments, as well as "<!--"
    @Test
    public void testPIsInInternalSubset() throws Exception
    {
        final String[] subsets = new String[] {
                "<?pi?>",
                "<?pi a > b <!-- c ?>",
                "<?pi doesn't ?>",
                "<?pi \"unclosed ] > ]> ?>",
                "<?pi a ? b ?? > c ??>",
                "<?pi it's \u00A7 \u4567 \uD83D\uDE00?><!ENTITY x '<?not a pi'>",
                "<!-- <?pi ' --><?pi --> ' ?><!ELEMENT root EMPTY><?pi <!-- ?>"
        };
        for (String subset : subsets) {
            _testInternalSubset(subset, subset);
        }
        _testInternalSubset("<?pi\r\nisn't\r?>\r\n", "<?pi\nisn't\n?>\n");
    }

    // [aalto-xml#145]: linefeeds must be retained (and normalized) regardless of chunking
    @Test
    public void testLinefeedsInInternalSubset() throws Exception
    {
        _testInternalSubset("\r\n<!-- isn't\r\nit\r-->\r<!ELEMENT root\r\nEMPTY>\r\n",
                "\n<!-- isn't\nit\n-->\n<!ELEMENT root\nEMPTY>\n");
    }

    // [aalto-xml#145]: comment located at various offsets wrt text buffer segment boundaries
    @Test
    public void testCommentsInLongInternalSubset() throws Exception
    {
        final String comment = "<!-- isn't \u00A7\r\n ] -->";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 400; ++i) {
            sb.append(comment);
            if ((i % 3) == 0) {
                sb.append(' ');
            }
        }
        final String subset = sb.toString();
        _testInternalSubset(subset, subset.replace("\r\n", "\n"));
    }

    // [aalto-xml#145]
    @Test
    public void testInvalidCommentInInternalSubset() throws Exception
    {
        final String XML = "<!DOCTYPE root SYSTEM 'x' [<!-- a -- b -->]><root/>";
        final AsyncXMLInputFactory f = newAsyncInputFactory();
        for (int chunkSize : CHUNK_SIZES) {
            AsyncXMLStreamReader<AsyncByteArrayFeeder> sr1 = f.createAsyncForByteArray();
            _testInvalidComment(sr1, new AsyncReaderWrapperForByteArray(sr1, chunkSize, XML));
            AsyncXMLStreamReader<AsyncByteBufferFeeder> sr2 = f.createAsyncForByteBuffer();
            _testInvalidComment(sr2, new AsyncReaderWrapperForByteBuffer(sr2, chunkSize, XML));
        }
    }

    /*
    /**********************************************************************
    /* Helper methods
    /**********************************************************************
     */
    
    private final static int[] CHUNK_SIZES = new int[] { 1, 2, 3, 4, 5, 7, 11, 100000 };

    private void _testInternalSubset(String subset, String expSubset) throws Exception
    {
        final String XML = "<!DOCTYPE root SYSTEM 'x' [" + subset + "]><!--after--><root/>";
        final AsyncXMLInputFactory f = newAsyncInputFactory();
        for (int chunkSize : CHUNK_SIZES) {
            AsyncXMLStreamReader<AsyncByteArrayFeeder> sr1 = f.createAsyncForByteArray();
            _testInternalSubset(sr1, new AsyncReaderWrapperForByteArray(sr1, chunkSize, XML), expSubset);
            AsyncXMLStreamReader<AsyncByteBufferFeeder> sr2 = f.createAsyncForByteBuffer();
            _testInternalSubset(sr2, new AsyncReaderWrapperForByteBuffer(sr2, chunkSize, XML), expSubset);
        }
    }

    private void _testInternalSubset(AsyncXMLStreamReader<?> sr, AsyncReaderWrapper reader,
            String expSubset) throws Exception
    {
        try {
            assertTokenType(DTD, verifyStart(reader));
            assertEquals("root", sr.getPrefixedName());
            assertEquals(expSubset, sr.getText());
            assertTokenType(COMMENT, reader.nextToken());
            assertEquals("after", reader.currentText());
            assertTokenType(START_ELEMENT, reader.nextToken());
            assertTokenType(END_ELEMENT, reader.nextToken());
            assertTokenType(END_DOCUMENT, reader.nextToken());
        } finally {
            sr.close();
        }
    }

    private void _testInvalidComment(AsyncXMLStreamReader<?> sr, AsyncReaderWrapper reader) throws Exception
    {
        try {
            verifyStart(reader);
            fail("Should not pass");
        } catch (XMLStreamException e) {
            verifyException(e, "--");
        } finally {
            sr.close();
        }
    }

    private void _testSimplest(final String spaces, final int chunkSize) throws Exception
    {
        final String XML = spaces + "<!DOCTYPE root>  <root />";

        final AsyncXMLInputFactory f = new InputFactoryImpl();

        //test for byte array
        AsyncXMLStreamReader<AsyncByteArrayFeeder> sr_array = null;
        try {
            sr_array = f.createAsyncForByteArray();
            final AsyncReaderWrapperForByteArray reader_array = new AsyncReaderWrapperForByteArray(sr_array, chunkSize, XML);
            _testSimplest(sr_array, reader_array);
        } finally {
            if (sr_array != null) {
                sr_array.close();
            }
        }

        //test for byte buffer
        AsyncXMLStreamReader<AsyncByteBufferFeeder> sr_buffer = null;
        try {
            sr_buffer = f.createAsyncForByteBuffer();
            final AsyncReaderWrapperForByteBuffer reader_buffer = new AsyncReaderWrapperForByteBuffer(sr_buffer, chunkSize, XML);
            _testSimplest(sr_buffer, reader_buffer);
        } finally {
            if (sr_buffer != null) {
                sr_buffer.close();
            }
        }
    }

    private void _testSimplest(final AsyncXMLStreamReader<?> sr, final AsyncReaderWrapper reader) throws Exception
    {
        int t = verifyStart(reader);
        assertTokenType(DTD, t);
        // as per Stax API, can't call getLocalName (ugh), but Stax2 gives us this:
        assertEquals("root", sr.getPrefixedName());
        assertTokenType(START_ELEMENT, reader.nextToken());
        assertTokenType(END_ELEMENT, reader.nextToken());
    }

    private void _testWithIds(final String spaces, final int chunkSize) throws Exception
    {
        final String PUBLIC_ID = "-//OASIS//DTD DITA Topic//EN";
        final String SYSTEM_ID = "file:/topic.dtd";
        _testWithIds(spaces, chunkSize, PUBLIC_ID, SYSTEM_ID);
    }

    private void _testWithIds(String spaces, int chunkSize, String PUBLIC_ID, String SYSTEM_ID) throws Exception {
        final String XML = spaces + "<!DOCTYPE root PUBLIC '" + PUBLIC_ID + "' \"" + SYSTEM_ID + "\"><root/>";

        final AsyncXMLInputFactory f = new InputFactoryImpl();

        //test for byte array
        AsyncXMLStreamReader<AsyncByteArrayFeeder> sr_array = null;
        try {
            sr_array = f.createAsyncForByteArray();
            final AsyncReaderWrapperForByteArray reader_array = new AsyncReaderWrapperForByteArray(sr_array, chunkSize, XML);
            _testWithIds(sr_array, reader_array, PUBLIC_ID, SYSTEM_ID);
        } finally {
            if (sr_array != null) {
                sr_array.close();
            }
        }

        //test for byte buffer
        AsyncXMLStreamReader<AsyncByteBufferFeeder> sr_buffer = null;
        try {
            sr_buffer = f.createAsyncForByteBuffer();
            final AsyncReaderWrapperForByteBuffer reader_buffer = new AsyncReaderWrapperForByteBuffer(sr_buffer, chunkSize, XML);
            _testWithIds(sr_buffer, reader_buffer, PUBLIC_ID, SYSTEM_ID);
        } finally {
            if (sr_buffer != null) {
                sr_buffer.close();
            }
        }
    }

    private void _testWithIds(final AsyncXMLStreamReader<?> sr, final AsyncReaderWrapper reader, final String PUBLIC_ID, final String SYSTEM_ID) throws Exception
    {
        int t = verifyStart(reader);
        assertTokenType(DTD, t);
        assertTokenType(DTD, sr.getEventType());
        assertEquals("root", sr.getPrefixedName());
        assertEquals(PUBLIC_ID, sr.getDTDInfo().getDTDPublicId());
        assertEquals(SYSTEM_ID, sr.getDTDInfo().getDTDSystemId());

        assertTokenType(START_ELEMENT, reader.nextToken());
        assertTokenType(END_ELEMENT, reader.nextToken());
    }

    private void _testFull(final String spaces, final boolean checkValue, final int chunkSize) throws Exception
    {
        final String SYSTEM_ID = "file:/something";
        final String INTERNAL_SUBSET = "<!--My dtd-->\n"
                + "<!ELEMENT html (head, body)>"
                + "<!ATTLIST head title CDATA #IMPLIED>";
        String XML = spaces + "<!DOCTYPE root SYSTEM '" + SYSTEM_ID + "' [" + INTERNAL_SUBSET + "]>\n<root/>";

        final AsyncXMLInputFactory f = new InputFactoryImpl();

        //test for byte array
        AsyncXMLStreamReader<AsyncByteArrayFeeder> sr_array = null;
        try {
            sr_array = f.createAsyncForByteArray();
            final AsyncReaderWrapperForByteArray reader_array = new AsyncReaderWrapperForByteArray(sr_array, chunkSize, XML);
            _testFull(sr_array, reader_array, checkValue, SYSTEM_ID, INTERNAL_SUBSET);
        } finally {
            if (sr_array != null) {
                sr_array.close();
            }
        }

        //test for byte buffer
        AsyncXMLStreamReader<AsyncByteBufferFeeder> sr_buffer = null;
        try {
            sr_buffer = f.createAsyncForByteBuffer();
            final AsyncReaderWrapperForByteBuffer reader_buffer = new AsyncReaderWrapperForByteBuffer(sr_buffer, chunkSize, XML);
            _testFull(sr_buffer, reader_buffer, checkValue, SYSTEM_ID, INTERNAL_SUBSET);
        } finally {
            if (sr_buffer != null) {
                sr_buffer.close();
            }
        }
    }

    private void _testFull(final AsyncXMLStreamReader<?> sr, final AsyncReaderWrapper reader, final boolean checkValue, final String SYSTEM_ID, final String INTERNAL_SUBSET) throws Exception
    {
        int t = verifyStart(reader);
        assertTokenType(DTD, t);
        if (checkValue) {
            assertNull(sr.getDTDInfo().getDTDPublicId());
            assertEquals(SYSTEM_ID, sr.getDTDInfo().getDTDSystemId());
            assertEquals("root", sr.getPrefixedName());
            final String subset = sr.getText();
            assertEquals(INTERNAL_SUBSET, subset);
        }
        assertTokenType(START_ELEMENT, reader.nextToken());
        assertTokenType(END_ELEMENT, reader.nextToken());
        assertTokenType(END_DOCUMENT, reader.nextToken());
        assertFalse(sr.hasNext());
    }

    private void _testInvalidDup(final String spaces, final int chunkSize) throws Exception
    {
        final String XML = spaces + "<!DOCTYPE root> <!DOCTYPE root> <root />";

        final AsyncXMLInputFactory f = new InputFactoryImpl();

        //test for byte array
        AsyncXMLStreamReader<AsyncByteArrayFeeder> sr_array = null;
        try {
            sr_array = f.createAsyncForByteArray();
            final AsyncReaderWrapperForByteArray reader_array = new AsyncReaderWrapperForByteArray(sr_array, chunkSize, XML);
            _testInvalidDup(sr_array, reader_array);
        } finally {
            if (sr_array != null) {
                sr_array.close();
            }
        }

        //test for byte buffer
        AsyncXMLStreamReader<AsyncByteBufferFeeder> sr_buffer = null;
        try {
            sr_buffer = f.createAsyncForByteBuffer();
            final AsyncReaderWrapperForByteBuffer reader_buffer = new AsyncReaderWrapperForByteBuffer(sr_buffer, chunkSize, XML);
            _testInvalidDup(sr_buffer, reader_buffer);
        } finally {
            if (sr_buffer != null) {
                sr_buffer.close();
            }
        }
    }

    private void _testInvalidDup(final AsyncXMLStreamReader<?> sr, final AsyncReaderWrapper reader) throws Exception
    {
        int t = verifyStart(reader);
        assertTokenType(DTD, t);
        assertEquals("root", sr.getPrefixedName());

        // so far so good, but not any more:
        try {
            reader.nextToken();
        } catch (XMLStreamException e) {
            verifyException(e, "Duplicate DOCTYPE declaration");
        }
    }
}

package async;

import javax.xml.stream.XMLStreamException;

import com.fasterxml.aalto.AsyncByteArrayFeeder;
import com.fasterxml.aalto.AsyncByteBufferFeeder;
import com.fasterxml.aalto.AsyncXMLInputFactory;
import com.fasterxml.aalto.AsyncXMLStreamReader;
import com.fasterxml.aalto.stax.InputFactoryImpl;

import static com.fasterxml.aalto.AsyncXMLStreamReader.EVENT_INCOMPLETE;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class TestXmlDeclaration extends AsyncTestBase
{
    private final int[] CHUNK_SIZES = new int[] { 1, 2, 3, 5, 9, 33, 128 };

    @Test
    public void testUtf8BomWithoutDeclaration() throws Exception
    {
        _testUtf8Bom("\uFEFF<root/>", false);
        _testUtf8Bom("\uFEFF  <root/>", false);
    }

    @Test
    public void testUtf8BomWithDeclaration() throws Exception
    {
        _testUtf8Bom("\uFEFF<?xml version='1.0' encoding='UTF-8'?><root/>", true);
    }

    @Test
    public void testUtf8BomOnlyAtStart() throws Exception
    {
        final AsyncXMLInputFactory f = new InputFactoryImpl();
        for (int chunkSize : CHUNK_SIZES) {
            AsyncXMLStreamReader<AsyncByteArrayFeeder> srArray = f.createAsyncForByteArray();
            _verifyBomInText(new AsyncReaderWrapperForByteArray(srArray, chunkSize, "\uFEFF<root>\uFEFF</root>"));
            srArray.close();

            AsyncXMLStreamReader<AsyncByteBufferFeeder> srBuffer = f.createAsyncForByteBuffer();
            _verifyBomInText(new AsyncReaderWrapperForByteBuffer(srBuffer, chunkSize, "\uFEFF<root>\uFEFF</root>"));
            srBuffer.close();
        }
    }

    private void _verifyBomInText(AsyncReaderWrapper reader) throws Exception
    {
        assertTokenType(START_DOCUMENT, reader.nextToken());
        assertTokenType(START_ELEMENT, reader.nextToken());
        assertTokenType(CHARACTERS, reader.nextToken());
        assertEquals("\uFEFF", reader.currentText());
        assertTokenType(END_ELEMENT, reader.nextToken());
        assertTokenType(END_DOCUMENT, reader.nextToken());
    }

    @Test
    public void testIncompleteUtf8Bom() throws Exception
    {
        final AsyncXMLInputFactory f = new InputFactoryImpl();
        byte[] bytes = { (byte) 0xEF, (byte) 0xBB };
        for (int chunkSize : CHUNK_SIZES) {
            AsyncXMLStreamReader<AsyncByteArrayFeeder> srArray = f.createAsyncForByteArray();
            _verifyIncompleteBom(new AsyncReaderWrapperForByteArray(srArray, chunkSize, bytes));
            srArray.close();

            AsyncXMLStreamReader<AsyncByteBufferFeeder> srBuffer = f.createAsyncForByteBuffer();
            _verifyIncompleteBom(new AsyncReaderWrapperForByteBuffer(srBuffer, chunkSize, bytes));
            srBuffer.close();
        }
    }

    private void _verifyIncompleteBom(AsyncReaderWrapper reader)
    {
        XMLStreamException e = assertThrows(XMLStreamException.class, reader::nextToken);
        verifyException(e, "Incomplete UTF-8 byte order mark");
    }

    @Test
    public void testUtf8BomWithConflictingEncoding() throws Exception
    {
        final AsyncXMLInputFactory f = new InputFactoryImpl();
        for (String enc : new String[] { "ISO-8859-1", "US-ASCII" }) {
            final String xml = "\uFEFF<?xml version='1.0' encoding='"+enc+"'?><root>\u00E9</root>";
            for (int chunkSize : CHUNK_SIZES) {
                AsyncXMLStreamReader<AsyncByteArrayFeeder> srArray = f.createAsyncForByteArray();
                _verifyConflictingEncoding(new AsyncReaderWrapperForByteArray(srArray, chunkSize, xml), enc);
                srArray.close();

                AsyncXMLStreamReader<AsyncByteBufferFeeder> srBuffer = f.createAsyncForByteBuffer();
                _verifyConflictingEncoding(new AsyncReaderWrapperForByteBuffer(srBuffer, chunkSize, xml), enc);
                srBuffer.close();
            }
        }
    }

    private void _verifyConflictingEncoding(AsyncReaderWrapper reader, String enc)
    {
        XMLStreamException e = assertThrows(XMLStreamException.class, reader::nextToken);
        verifyException(e, "Declared encoding '"+enc+"' conflicts with UTF-8 byte order mark");
    }

    // Input that ends before it is known whether there is an XML declaration
    // must be reported as an error, with and without BOM
    @Test
    public void testTruncatedAtStart() throws Exception
    {
        final AsyncXMLInputFactory f = new InputFactoryImpl();
        for (String xml : new String[] { "<", "<?", "<?xm", "\uFEFF", "\uFEFF<", "\uFEFF<?" }) {
            for (int chunkSize : CHUNK_SIZES) {
                AsyncXMLStreamReader<AsyncByteArrayFeeder> srArray = f.createAsyncForByteArray();
                _verifyTruncated(new AsyncReaderWrapperForByteArray(srArray, chunkSize, xml));
                srArray.close();

                AsyncXMLStreamReader<AsyncByteBufferFeeder> srBuffer = f.createAsyncForByteBuffer();
                _verifyTruncated(new AsyncReaderWrapperForByteBuffer(srBuffer, chunkSize, xml));
                srBuffer.close();
            }
        }
    }

    private void _verifyTruncated(AsyncReaderWrapper reader)
    {
        XMLStreamException e = assertThrows(XMLStreamException.class, reader::nextToken);
        verifyException(e, "Unexpected End-of-input in prolog");
    }

    private void _testUtf8Bom(String xml, boolean declaration) throws Exception
    {
        final AsyncXMLInputFactory f = new InputFactoryImpl();
        for (int chunkSize : CHUNK_SIZES) {
            AsyncXMLStreamReader<AsyncByteArrayFeeder> srArray = f.createAsyncForByteArray();
            _verifyUtf8Bom(srArray, new AsyncReaderWrapperForByteArray(srArray, chunkSize, xml), declaration);
            srArray.close();

            AsyncXMLStreamReader<AsyncByteBufferFeeder> srBuffer = f.createAsyncForByteBuffer();
            _verifyUtf8Bom(srBuffer, new AsyncReaderWrapperForByteBuffer(srBuffer, chunkSize, xml), declaration);
            srBuffer.close();
        }
    }

    private void _verifyUtf8Bom(AsyncXMLStreamReader<?> sr, AsyncReaderWrapper reader,
            boolean declaration) throws Exception
    {
        assertTokenType(START_DOCUMENT, reader.nextToken());
        assertEquals("UTF-8", sr.getEncoding());
        assertEquals(declaration ? "1.0" : null, sr.getVersion());
        assertEquals(declaration ? "UTF-8" : null, sr.getCharacterEncodingScheme());
        assertTokenType(START_ELEMENT, reader.nextToken());
        assertEquals("root", sr.getLocalName());
        assertTokenType(END_ELEMENT, reader.nextToken());
        assertTokenType(END_DOCUMENT, reader.nextToken());
    }

    @Test
    public void testNoDeclaration() throws Exception
    {
        final AsyncXMLInputFactory f = new InputFactoryImpl();
        for (final String XML : new String[] { "   <root />", "<root/>" }) {
            for (final int chunkSize : CHUNK_SIZES) {
                //test for byte array
                AsyncXMLStreamReader<AsyncByteArrayFeeder> sr_array = f.createAsyncForByteArray();
                final AsyncReaderWrapperForByteArray reader_array = new AsyncReaderWrapperForByteArray(sr_array, chunkSize, XML);
                _testNoDeclaration(sr_array, reader_array);
                sr_array.close();

                //test for byte buffer
                AsyncXMLStreamReader<AsyncByteBufferFeeder> sr_buffer = f.createAsyncForByteBuffer();
                final AsyncReaderWrapperForByteBuffer reader_buffer = new AsyncReaderWrapperForByteBuffer(sr_buffer, chunkSize, XML);
                _testNoDeclaration(sr_buffer, reader_buffer);
                sr_buffer.close();
            }
        }
    }

    private void _testNoDeclaration(final AsyncXMLStreamReader<?> sr, final AsyncReaderWrapper reader) throws Exception
    {
        assertEquals(EVENT_INCOMPLETE, reader.currentToken());
        assertTokenType(START_DOCUMENT, reader.nextToken());
        // no info, however; except for encoding auto-detection
        assertNull(sr.getCharacterEncodingScheme());
        assertEquals("UTF-8", sr.getEncoding());
        assertNull(sr.getVersion());
        assertFalse(sr.standaloneSet());

        assertTokenType(START_ELEMENT, reader.nextToken());
        assertEquals("root", sr.getLocalName());
    }

    @Test
    public void testVersionOnlyDeclaration() throws Exception
    {
        final String XML = "<?xml version='1.0' ?><root />";
        final AsyncXMLInputFactory f = new InputFactoryImpl();

        for (final int chunkSize : CHUNK_SIZES) {
            //test for byte array
            AsyncXMLStreamReader<AsyncByteArrayFeeder> sr_array = f.createAsyncForByteArray();
            final AsyncReaderWrapperForByteArray reader_array = new AsyncReaderWrapperForByteArray(sr_array, chunkSize, XML);
            _testVersionOnlyDeclaration(sr_array, reader_array);
            sr_array.close();

            //test for byte buffer
            AsyncXMLStreamReader<AsyncByteBufferFeeder> sr_buffer = f.createAsyncForByteBuffer();
            final AsyncReaderWrapperForByteBuffer reader_buffer = new AsyncReaderWrapperForByteBuffer(sr_buffer, chunkSize, XML);
            _testVersionOnlyDeclaration(sr_buffer, reader_buffer);
            sr_buffer.close();
        }
    }

    private void _testVersionOnlyDeclaration(final AsyncXMLStreamReader<?> sr, final AsyncReaderWrapper reader) throws Exception
    {
        assertEquals(EVENT_INCOMPLETE, reader.currentToken());
        assertTokenType(START_DOCUMENT, reader.nextToken());
        assertNull(sr.getCharacterEncodingScheme());
        assertEquals("UTF-8", sr.getEncoding());
        assertEquals("1.0", sr.getVersion());
        assertFalse(sr.standaloneSet());

        assertTokenType(START_ELEMENT, reader.nextToken());
        assertEquals("root", sr.getLocalName());
    }

    @Test
    public void testEncodingDeclaration() throws Exception
    {
        final String XML = "<?xml version= \"1.0\"   encoding='UTF-8' ?><root/>";
        final AsyncXMLInputFactory f = new InputFactoryImpl();

        for (final int chunkSize : CHUNK_SIZES) {
            //test for byte array
            AsyncXMLStreamReader<AsyncByteArrayFeeder> sr_array = f.createAsyncForByteArray();
            final AsyncReaderWrapperForByteArray reader_array = new AsyncReaderWrapperForByteArray(sr_array, chunkSize, XML);
            _testEncodingDeclaration(sr_array, reader_array);
            sr_array.close();

            //test for byte buffer
            AsyncXMLStreamReader<AsyncByteBufferFeeder> sr_buffer = f.createAsyncForByteBuffer();
            final AsyncReaderWrapperForByteBuffer reader_buffer = new AsyncReaderWrapperForByteBuffer(sr_buffer, chunkSize, XML);
            _testEncodingDeclaration(sr_buffer, reader_buffer);
            sr_buffer.close();
        }
    }

    private void _testEncodingDeclaration(final AsyncXMLStreamReader<?> sr, final AsyncReaderWrapper reader) throws Exception
    {
        assertEquals(EVENT_INCOMPLETE, reader.currentToken());
        assertTokenType(START_DOCUMENT, reader.nextToken());
        assertEquals("UTF-8", sr.getEncoding());
        assertEquals("UTF-8", sr.getCharacterEncodingScheme());
        assertEquals("1.0", sr.getVersion());
        assertFalse(sr.standaloneSet());

        assertTokenType(START_ELEMENT, reader.nextToken());
        assertEquals("root", sr.getLocalName());
    }

    @Test
    public void testStandAloneDeclaration() throws Exception
    {
        final String XML = "<?xml version  ='1.0' encoding=\"UTF-8\"  standalone='yes' ?>  <root />";
        final AsyncXMLInputFactory f = new InputFactoryImpl();

        for (final int chunkSize : CHUNK_SIZES) {
            //test for byte array
            AsyncXMLStreamReader<AsyncByteArrayFeeder> sr_array = f.createAsyncForByteArray();
            final AsyncReaderWrapperForByteArray reader_array = new AsyncReaderWrapperForByteArray(sr_array, chunkSize, XML);
            _testStandAloneDeclaration(sr_array, reader_array);
            sr_array.close();

            //test for byte buffer
            AsyncXMLStreamReader<AsyncByteBufferFeeder> sr_buffer = f.createAsyncForByteBuffer();
            final AsyncReaderWrapperForByteBuffer reader_buffer = new AsyncReaderWrapperForByteBuffer(sr_buffer, chunkSize, XML);
            _testStandAloneDeclaration(sr_buffer, reader_buffer);
            sr_buffer.close();
        }
    }

    private void _testStandAloneDeclaration(final AsyncXMLStreamReader<?> sr, final AsyncReaderWrapper reader) throws Exception
    {
        assertEquals(EVENT_INCOMPLETE, reader.currentToken());
        assertTokenType(START_DOCUMENT, reader.nextToken());
        assertEquals("UTF-8", sr.getEncoding());
        assertEquals("UTF-8", sr.getCharacterEncodingScheme());
        assertEquals("1.0", sr.getVersion());
        assertTrue(sr.standaloneSet());
        assertTrue(sr.isStandalone());

        assertTokenType(START_ELEMENT, reader.nextToken());
        assertEquals("root", sr.getLocalName());
    }

    @Test
    public void testStandAloneDeclaration2() throws Exception
    {
        final String XML = "<?xml version=\"1.0\" standalone='yes'?>\n<root/>";
        final AsyncXMLInputFactory f = new InputFactoryImpl();

        for (final int chunkSize : CHUNK_SIZES) {
            //test for byte array
            AsyncXMLStreamReader<AsyncByteArrayFeeder> sr_array = f.createAsyncForByteArray();
            final AsyncReaderWrapperForByteArray reader_array = new AsyncReaderWrapperForByteArray(sr_array, chunkSize, XML);
            _testStandAloneDeclaration2(sr_array, reader_array);
            sr_array.close();

            //test for byte buffer
            AsyncXMLStreamReader<AsyncByteBufferFeeder> sr_buffer = f.createAsyncForByteBuffer();
            final AsyncReaderWrapperForByteBuffer reader_buffer = new AsyncReaderWrapperForByteBuffer(sr_buffer, chunkSize, XML);
            _testStandAloneDeclaration2(sr_buffer, reader_buffer);
            sr_buffer.close();
        }
    }

    private void _testStandAloneDeclaration2(final AsyncXMLStreamReader<?> sr, final AsyncReaderWrapper reader) throws Exception
    {
        assertEquals(EVENT_INCOMPLETE, reader.currentToken());
        assertTokenType(START_DOCUMENT, reader.nextToken());
        assertEquals("UTF-8", sr.getEncoding());
        assertNull(sr.getCharacterEncodingScheme());
        assertEquals("1.0", sr.getVersion());
        assertTrue(sr.standaloneSet());
        assertTrue(sr.isStandalone());

        assertTokenType(START_ELEMENT, reader.nextToken());
        assertEquals("root", sr.getLocalName());
    }
}

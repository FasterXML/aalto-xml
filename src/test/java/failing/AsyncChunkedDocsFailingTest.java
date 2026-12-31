package failing;

import org.junit.jupiter.api.Test;

import async.AsyncChunkedTestBase;

/**
 * Reproducers for problems of async parser: blocking parser handles these correctly.
 */
public class AsyncChunkedDocsFailingTest extends AsyncChunkedTestBase
{
    // Not checked if at the beginning of text, or if split across chunks
    @Test
    public void testCDataEndMarkerInText() throws Exception
    {
        verifyFails("<root>a]]>b</root>", "String ']]>' not allowed in textual content");
    }

    @Test
    public void testCDataEndMarkerAtStartOfText() throws Exception
    {
        verifyFails("<root>]]></root>", "String ']]>' not allowed in textual content");
    }
}

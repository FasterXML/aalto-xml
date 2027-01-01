package async;

import org.junit.jupiter.api.Test;

/**
 * Tests for handling of "]]>" (and its parts) in text, where it is not allowed.
 */
public class AsyncCDataEndMarkerTest extends AsyncChunkedTestBase
{
    private final static String MSG = "String ']]>' not allowed in textual content";

    @Test
    public void testCDataEndMarkerInText() throws Exception
    {
        verifyFails("<root>a]]>b</root>", MSG);
        verifyFails("<root>abcd]]]]>b</root>", MSG);
        verifyFails("<root>\u00e9]]></root>", MSG);
        verifyFails("<root>a\r]]></root>", MSG);
    }

    @Test
    public void testCDataEndMarkerAtStartOfText() throws Exception
    {
        verifyFails("<root>]]></root>", MSG);
        verifyFails("<root>]]]></root>", MSG);
        verifyFails("<root><a/>]]></root>", MSG);
    }

    @Test
    public void testCDataEndMarkerAfterEntity() throws Exception
    {
        verifyFails("<root>&lt;]]></root>", MSG);
        verifyFails("<root>&#65;]]></root>", MSG);
        verifyFails("<root>a&#x5d;]]></root>", MSG);
        verifyFails("<root>&unknown;]]></root>", MSG);
    }

    // Parts of the marker, or ones separated by other content, are fine
    @Test
    public void testPartialCDataEndMarkerAllowed() throws Exception
    {
        verifyText("]");
        verifyText("]]");
        verifyText("]]]]]]]]");
        verifyText(">");
        verifyText("]>");
        verifyText("a]>b]]b>]a]>");
        verifyText("]]\u00e9>");
        verifyText("]]\uD83D\uDE00>");
        verifyText("]] >]]\n>");
    }

    @Test
    public void testCDataEndMarkerWithEntities() throws Exception
    {
        verifyText("]]&gt;", "]]>");
        verifyText("&#93;]>", "]]>");
        verifyText("]&#x5d;>", "]]>");
        verifyText("a]&#93;&gt;]]&amp;>", "a]]>]]&>");
    }

    @Test
    public void testCDataEndMarkerSplitByMarkup() throws Exception
    {
        verifyEvents("<root>]]<a/>>]<!--]-->]<?p ]?>></root>",
                "<root>T[]]]<a></a>T[>]]#[]]T[]]?[p|]]T[>]</root>",
                "<root>T[]<a></a>T[]#[]T[]?[p]T[]</root>");
        verifyEvents("<root>]]&unknown;></root>",
                "<root>T[]]]&[unknown]T[>]</root>", "<root>T[]&[unknown]T[]</root>");
        // may report CDATA as text, so only verify that it is accepted
        forAll(ALL_MODES, (chunkSize, useBuffer, mode) -> {
            final ChunkedInput input = new ChunkedInput(createReader(useBuffer, mode),
                    utf8("<root>]]<![CDATA[>]]]]>></root>"), chunkSize);
            while (input.nextToken() != END_DOCUMENT) { }
        });
    }

    private void verifyText(String text) throws Exception {
        verifyText(text, text);
    }

    private void verifyText(String xmlText, String exp) throws Exception {
        verifyEvents("<root>"+xmlText+"</root>", "<root>T["+exp+"]</root>", "<root>T[]</root>");
    }
}

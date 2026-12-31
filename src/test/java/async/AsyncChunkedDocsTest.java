package async;

import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.Set;

import org.junit.jupiter.api.Test;


/**
 * Tests that verify events of well-formed documents, regardless of how input is split.
 */
public class AsyncChunkedDocsTest extends AsyncChunkedTestBase
{
    // 2-, 3- and 4-byte UTF-8 characters
    private final static String MULTI = "\u00E9\u4567\uD83D\uDE00";

    // Enough to require multiple text segments (first one being 500 characters)
    private final static int LONG_TEXT = 4800;

    private final static Set<Mode> COALESCING = EnumSet.of(Mode.READ_COALESCING, Mode.SKIP_COALESCING);
    private final static Set<Mode> NON_COALESCING = EnumSet.complementOf(EnumSet.copyOf(COALESCING));


    /*
    /**********************************************************************
    /* Elements, attributes
    /**********************************************************************
     */

    @Test
    public void testSpaceInElements() throws Exception
    {
        for (String ws : new String[] { " ", "\t", "\n", "\r", "\r\n", " \r\n\t\r \n" }) {
            verifyRoot("<root"+ws+"a"+ws+"="+ws+"'1'"+ws+"b='2'"+ws+"><leaf"+ws+"/><leaf c='3'"+ws+"/></root"+ws+">",
                    "<root a=\"1\" b=\"2\"><leaf></leaf><leaf c=\"3\"></leaf></root>");
        }
    }

    // Names are handled 4 bytes at a time
    @Test
    public void testNameLengths() throws Exception
    {
        String name = "";
        for (int i = 0; i < 20; ++i) {
            name += (char) ('a' + i);
            verifyRoot("<"+name+" "+name+"='x'></"+name+">",
                    "<"+name+" "+name+"=\"x\"></"+name+">");
            verifyRoot("<"+name+"><b/></"+name+" >", "<"+name+"><b></b></"+name+">");
        }
        // and then one requiring internal buffers to be expanded
        name = repeat("abcdefg", 60);
        verifyRoot("<"+name+"><b/></"+name+">", "<"+name+"><b></b></"+name+">");
    }

    @Test
    public void testMultiByteNames() throws Exception
    {
        verifyRoot("<\u00E9l\u00E9ment \u4E00\u4E01='1'><a\u00E9/></\u00E9l\u00E9ment>",
                "<\u00E9l\u00E9ment \u4E00\u4E01=\"1\"><a\u00E9></a\u00E9></\u00E9l\u00E9ment>");
    }

    @Test
    public void testAttributeValues() throws Exception
    {
        verifyAttrValue("", "");
        verifyAttrValue(MULTI, MULTI);
        verifyAttrValue("x"+MULTI+"y"+MULTI, "x"+MULTI+"y"+MULTI);
        verifyAttrValue("a\nb\tc\rd\r\ne", "a b c d e");
        verifyAttrValue("\r", " ");
        verifyAttrValue("\r\n", " ");
        verifyAttrValue("\">", "\">");
    }

    @Test
    public void testEntitiesInAttributeValues() throws Exception
    {
        verifyAttrValue("&amp;&lt;&gt;&apos;&quot;", "&<>'\"");
        verifyAttrValue("[&amp;]", "[&]");
        verifyAttrValue("&#65;&#0066;&#x43;&#x4a;&#x4A;", "ABCJJ");
        verifyAttrValue("&#10;&#xD;", "\n\r");
        verifyAttrValue("&#128512;-&#x1F600;-&#x1f600;", "\uD83D\uDE00-\uD83D\uDE00-\uD83D\uDE00");
    }

    @Test
    public void testLongAttributeValues() throws Exception
    {
        // Different offsets, to have different characters at the point where buffer gets full
        for (int i = 0; i < 4; ++i) {
            String prefix = "abcd".substring(0, i);
            String value = prefix + repeat("0123"+MULTI, 100);
            verifyAttrValue(value, value);
            verifyAttrValue(prefix + repeat("&#x1F600;", 300), prefix + repeat("\uD83D\uDE00", 300));
            verifyAttrValue(prefix + repeat("\r\n", 300), prefix + repeat(" ", 300));
        }
    }

    @Test
    public void testManyAttributes() throws Exception
    {
        StringBuilder in = new StringBuilder("<root");
        StringBuilder exp = new StringBuilder("<root");
        for (int i = 0; i < 50; ++i) {
            in.append(" attr").append(i).append("='").append(i).append('\'');
            exp.append(" attr").append(i).append("=\"").append(i).append('"');
        }
        verifyRoot(in+"/>", exp+"></root>");
    }

    private void verifyAttrValue(String value, String exp) throws Exception
    {
        verifyRoot("<root attr='"+value+"' b=''/>", "<root attr=\""+exp+"\" b=\"\"></root>");
    }

    /*
    /**********************************************************************
    /* Namespaces
    /**********************************************************************
     */

    @Test
    public void testNamespaceBindings() throws Exception
    {
        verifyRoot("<root xmlns='urn:1' xmlns:ns='urn:2' ns:a='1' b='2'><ns:leaf/><leaf xmlns=''/><leaf/></root>",
                "<{urn:1}root {urn:2}ns:a=\"1\" b=\"2\" xmlns=\"urn:1\" xmlns:ns=\"urn:2\">"
                +"<{urn:2}ns:leaf></leaf><leaf xmlns=\"\"></leaf><{urn:1}leaf></leaf></root>");
    }

    // Element and attribute may use prefix before it is declared, or re-bind it
    @Test
    public void testLateNamespaceBindings() throws Exception
    {
        verifyRoot("<ns:root ns:a='1' xmlns:ns='urn:1'><ns:b ns:a='2' xmlns:ns='urn:2'/><ns:c/></ns:root>",
                "<{urn:1}ns:root {urn:1}ns:a=\"1\" xmlns:ns=\"urn:1\">"
                +"<{urn:2}ns:b {urn:2}ns:a=\"2\" xmlns:ns=\"urn:2\"></b><{urn:1}ns:c></c></root>");
    }

    @Test
    public void testNamespaceValues() throws Exception
    {
        verifyNsValue("urn:"+MULTI, "urn:"+MULTI);
        verifyNsValue(MULTI+MULTI, MULTI+MULTI);
        verifyNsValue("a\nb\tc\rd\r\ne", "a b c d e");
        verifyNsValue("urn:x?a&amp;b", "urn:x?a&b");
        verifyNsValue("&lt;&gt;&apos;&quot;", "<>'\"");
        verifyNsValue("&#65;&#x42;&#x4a;&#x4A;", "ABJJ");
        verifyNsValue("&#128512;&#x1F600;", "\uD83D\uDE00\uD83D\uDE00");
    }

    @Test
    public void testLongNamespaceValues() throws Exception
    {
        for (int i = 0; i < 4; ++i) {
            String prefix = "abcd".substring(0, i);
            String value = prefix + repeat("0123"+MULTI, 100);
            verifyNsValue(value, value);
            verifyNsValue(prefix + repeat("&#x1F600;", 300), prefix + repeat("\uD83D\uDE00", 300));
            verifyNsValue(prefix + repeat("\r\n", 300), prefix + repeat(" ", 300));
        }
    }

    private void verifyNsValue(String value, String exp) throws Exception
    {
        verifyRoot("<root xmlns='"+value+"'/>", "<{"+exp+"}root xmlns=\""+exp+"\"></root>");
        verifyRoot("<p:root xmlns:p='"+value+"'/>", "<{"+exp+"}p:root xmlns:p=\""+exp+"\"></root>");
    }

    /*
    /**********************************************************************
    /* Text, CDATA
    /**********************************************************************
     */

    @Test
    public void testText() throws Exception
    {
        verifyText("a", "a");
        verifyText(MULTI, MULTI);
        verifyText("x"+MULTI+"y"+MULTI, "x"+MULTI+"y"+MULTI);
        verifyText("\r", "\n");
        verifyText("a\rb\r\nc\n\r\r\n", "a\nb\nc\n\n\n");
        verifyText("a > b", "a > b");
    }

    @Test
    public void testBracketsInText() throws Exception
    {
        for (String text : new String[] { "]", "]]", "]]]", "]]]]]]", "a]", "a]]", "a]]]b", "]a]]b]]]c",
                "] ]>", "]] >", "a]>b", "]\u00E9]]\u00E9" }) {
            verifyText(text, text);
        }
        verifyText("a]]&gt;b", "a]]>b");
        verifyText("a]]\r\nb]\r", "a]]\nb]\n");
    }

    @Test
    public void testEntitiesInText() throws Exception
    {
        for (String prefix : new String[] { "", "a" }) {
            verifyText(prefix+"&amp;&lt;&gt;&apos;&quot;", prefix+"&<>'\"");
            verifyText(prefix+"&#65;&#0066;&#x43;&#x4a;&#x4A;", prefix+"ABCJJ");
            verifyText(prefix+"&#65;b&#67;d&#x45;f", prefix+"AbCdEf");
            verifyText(prefix+"&#128512;-&#x1F600;", prefix+"\uD83D\uDE00-\uD83D\uDE00");
        }
    }

    @Test
    public void testUnexpandedEntity() throws Exception
    {
        verifyEvents("<root>&general;</root>", "<root>&[general]</root>", "<root>&[general]</root>");
        verifyEvents("<root><a/>&general;<a/>&x;abc</root>",
                "<root><a></a>&[general]<a></a>&[x]T[abc]</root>", "<root><a></a>&[general]<a></a>&[x]T[]</root>");
        // names that start like those of pre-defined entities
        for (String name : new String[] { "am", "ampx", "ap", "apo", "aposx", "l", "ltx", "g", "gtx", "quo", "quotx" }) {
            verifyEvents("<root>&"+name+";</root>", "<root>&["+name+"]</root>", "<root>&["+name+"]</root>");
        }
        // Also if preceding text is skipped
        verifyEvents("<root>abc&general;def&amp;&x;</root>",
                "<root>T[abc]&[general]T[def&]&[x]</root>", "<root>T[]&[general]T[]&[x]</root>");
        verifyEvents("<root>\u00E9&x;&y;]]&z;\r&amp;&#65;&w;\r\n<a/></root>",
                "<root>T[\u00E9]&[x]&[y]T[]]]&[z]T[\n&A]&[w]T[\n]<a></a></root>",
                "<root>T[]&[x]&[y]T[]&[z]T[]&[w]T[]<a></a></root>");
    }

    @Test
    public void testLongText() throws Exception
    {
        for (int i = 0; i < 4; ++i) {
            String prefix = "abcd".substring(0, i);
            String text = prefix + repeatToLength("0123"+MULTI, LONG_TEXT);
            verifyText(text, text);
            verifyText(prefix + repeatToLength("\uD83D\uDE00", LONG_TEXT), prefix + repeatToLength("\uD83D\uDE00", LONG_TEXT));
            verifyText(prefix + repeat("&#x1F600;", 1500), prefix + repeat("\uD83D\uDE00", 1500));
            verifyText(prefix + repeatToLength("]]", LONG_TEXT), prefix + repeatToLength("]]", LONG_TEXT));
        }
    }

    @Test
    public void testLatin1() throws Exception
    {
        String text = "\u00E9\u00FF-\u00A7";
        for (String enc : new String[] { "ISO-8859-1", "iso-8859-1" }) {
            verifyEvents(ALL_MODES, ("<?xml version='1.0' encoding='"+enc+"'?><root xmlns='"+text+"' a='"+text+"'>"
                    +text+"<!--"+text+"--><?t "+text+"?></root>").getBytes(StandardCharsets.ISO_8859_1),
                    "<{"+text+"}root a=\""+text+"\" xmlns=\""+text+"\">T["+text+"]#["+text+"]?[t|"+text+"]</root>",
                    "<{"+text+"}root a=\""+text+"\" xmlns=\""+text+"\">T[]#[]?[t]</root>");
        }
    }

    @Test
    public void testCData() throws Exception
    {
        for (String text : new String[] { "", "a", "]", "]]", "]]]", "a]b]]c]]]d", "]>", "] ]>", "<&amp;>",
                MULTI, "x"+MULTI+"y"+MULTI }) {
            verifyCData(text, text);
        }
        verifyCData("\r", "\n");
        verifyCData("a\rb\r\nc\n\r\r\n", "a\nb\nc\n\n\n");
        byte[] mixed = utf8("<root>a<![CDATA[b]]>c<![CDATA[d]]></root>");
        verifyEvents(COALESCING, mixed, "<root>T[abcd]</root>", "<root>T[]</root>");
        verifyEvents(NON_COALESCING, mixed,
                "<root>T[a]C[b]T[c]C[d]</root>", "<root>T[]C[]T[]C[]</root>");
    }

    @Test
    public void testLongCData() throws Exception
    {
        for (int i = 0; i < 4; ++i) {
            String prefix = "abcd".substring(0, i);
            for (String content : new String[] { "0123"+MULTI, "\uD83D\uDE00", "]]", "]]a" }) {
                String text = prefix + repeatToLength(content, LONG_TEXT);
                verifyCData(text, text);
            }
        }
    }

    private void verifyText(String text, String exp) throws Exception {
        verifyEvents("<root>"+text+"</root>", "<root>T["+exp+"]</root>", "<root>T[]</root>");
        verifyEvents("<root><a/>"+text+"<a/></root>", "<root><a></a>T["+exp+"]<a></a></root>",
                "<root><a></a>T[]<a></a></root>");
    }

    private void verifyCData(String text, String exp) throws Exception
    {
        byte[] xml = utf8("<root><![CDATA["+text+"]]></root>");
        verifyEvents(NON_COALESCING, xml, "<root>C["+exp+"]</root>", "<root>C[]</root>");
        // reported as CHARACTERS when coalescing
        verifyEvents(COALESCING, xml, "<root>T["+exp+"]</root>", "<root>T[]</root>");
    }

    /*
    /**********************************************************************
    /* Comments, processing instructions
    /**********************************************************************
     */

    @Test
    public void testComments() throws Exception
    {
        for (String text : new String[] { "", "a", "-a", "a-b", "- - -a", "<a>&amp;]]>", MULTI, "x"+MULTI+"y"+MULTI }) {
            verifyComment(text, text);
        }
        verifyComment("\r", "\n");
        verifyComment("a\rb\r\nc\n\r\r\n", "a\nb\nc\n\n\n");
    }

    @Test
    public void testLongComments() throws Exception
    {
        for (int i = 0; i < 4; ++i) {
            String prefix = "abcd".substring(0, i);
            for (String content : new String[] { "0123"+MULTI, "\uD83D\uDE00" }) {
                String text = prefix + repeatToLength(content, LONG_TEXT);
                verifyComment(text, text);
            }
        }
    }

    // In prolog, tree and epilog
    private void verifyComment(String text, String exp) throws Exception {
        String xml = "<!--"+text+"-->";
        String event = "#["+exp+"]";
        verifyEvents(xml+"<root>"+xml+"</root>"+xml, event+"<root>"+event+"</root>"+event,
                "#[]<root>#[]</root>#[]");
    }

    @Test
    public void testProcessingInstructions() throws Exception
    {
        verifyPI("", "");
        // must not expose text of the preceding event
        verifyEvents("<!--abc--><?pi?><root>text<?pi?></root>", "#[abc]?[pi|]<root>T[text]?[pi|]</root>",
                "#[]?[pi]<root>T[]?[pi]</root>");
        verifyPI(" ", "");
        verifyPI(" \r\n\t\r data ", "data ");
        for (String data : new String[] { "a", "?", "??", "a?b", "a??", "? >", "<a>&amp;]]>",
                MULTI, "x"+MULTI+"y"+MULTI }) {
            verifyPI(" "+data, data);
        }
        verifyPI(" a\rb\r\nc\n\r\r\n", "a\nb\nc\n\n\n");
    }

    @Test
    public void testLongProcessingInstructions() throws Exception
    {
        for (int i = 0; i < 4; ++i) {
            String prefix = "abcd".substring(0, i);
            for (String content : new String[] { "0123"+MULTI, "\uD83D\uDE00" }) {
                String data = prefix + repeatToLength(content, LONG_TEXT);
                verifyPI(" "+data, data);
            }
        }
    }

    private void verifyPI(String data, String exp) throws Exception {
        String xml = "<?target"+data+"?>";
        String event = "?[target|"+exp+"]";
        verifyEvents(xml+"<root>"+xml+"</root>"+xml, event+"<root>"+event+"</root>"+event,
                "?[target]<root>?[target]</root>?[target]");
    }

    /*
    /**********************************************************************
    /* Prolog
    /**********************************************************************
     */

    @Test
    public void testDoctype() throws Exception
    {
        verifyDoctype("root", "null|null|");
        for (String ws : new String[] { " ", "\t", "\n", "\r", "\r\n", " \r\n\t\r \n" }) {
            verifyDoctype("root"+ws, "null|null|");
            verifyDoctype("root"+ws+"SYSTEM"+ws+"'sys'"+ws+"[]"+ws, "null|sys|");
            verifyDoctype("root"+ws+"PUBLIC"+ws+"\"pub\""+ws+"\"sys\""+ws+"[]"+ws, "pub|sys|");
            verifyDoctype("root"+ws+"SYSTEM"+ws+"'sys'"+ws, "null|sys|");
            verifyDoctype("root"+ws+"PUBLIC"+ws+"\"pub\""+ws+"\"sys\""+ws, "pub|sys|");
            verifyDoctype("root"+ws+"[]"+ws, "null|null|");
            verifyDoctype("root"+ws+"[<!ELEMENT root ANY>]"+ws, "null|null|<!ELEMENT root ANY>");
            verifyDoctype("root"+ws+"PUBLIC"+ws+"'pub'"+ws+"'sys'"+ws+"[<!ELEMENT root ANY>]"+ws,
                    "pub|sys|<!ELEMENT root ANY>");
        }
    }

    // [aalto-xml#158]
    @Test
    public void testNonAsciiSystemId() throws Exception
    {
        for (String id : new String[] { "\u00E9.dtd", "a/\u4567", "\uD83D\uDE00", "a\u00E9\u4567\uD83D\uDE00b" }) {
            verifyDoctype("root SYSTEM '"+id+"'", "null|"+id+"|");
            verifyDoctype("root PUBLIC 'pub' \""+id+"\" []", "pub|"+id+"|");
        }
        verifyEvents(ALL_MODES, "<?xml version='1.0' encoding='ISO-8859-1'?><!DOCTYPE root SYSTEM '\u00E9.dtd'><root/>"
                .getBytes(StandardCharsets.ISO_8859_1),
                "D[root|null|\u00E9.dtd|]<root></root>", "D[root]<root></root>");
    }

    // [aalto-xml#158]
    @Test
    public void testWhitespaceInPublicId() throws Exception
    {
        verifyDoctype("root PUBLIC 'a  b\nc\rd\r\ne \r\n\n f' 's'", "a b c d e f|s|");
        verifyDoctype("root PUBLIC 'a \n' 's'", "a|s|");
        verifyDoctype("root PUBLIC ' \n' 's'", "|s|");
        // long enough not to fit in a single text segment
        final String id = repeatToLength("abc def ", LONG_TEXT) + "x";
        verifyDoctype("root PUBLIC '"+id.replace(" ", " \r\n ")+"' 's'", id+"|s|");
    }

    // [aalto-xml#158]
    @Test
    public void testLinefeedsInSystemId() throws Exception
    {
        verifyDoctype("root SYSTEM 'a\nb\rc\r\nd\r\r\n\n\te\r'", "null|a\nb\nc\nd\n\n\n\te\n|");
        // other characters with special handling in attribute values, but not here
        verifyDoctype("root SYSTEM 'a&b;<\"'", "null|a&b;<\"|");
    }

    // Must not expose text of the preceding event
    @Test
    public void testDoctypeAfterComment() throws Exception
    {
        verifyEvents("<!--abc--><!DOCTYPE root><root/>", "#[abc]D[root|null|null|]<root></root>",
                "#[]D[root]<root></root>");
    }

    @Test
    public void testInternalSubset() throws Exception
    {
        for (String subset : new String[] { "<!ENTITY a ']>'>", "<!ENTITY a \"'>]\">",
                "<!-- ]> ' - \" --><!ENTITY a 'b'>", "<?pi ]> ' ? \" ?>", "%param;",
                "<!ENTITY a '"+MULTI+"'><!--"+MULTI+"-->" }) {
            verifyDoctype("root SYSTEM 'sys' ["+subset+"]", "null|sys|"+subset);
            verifyDoctype("root ["+subset+"]", "null|null|"+subset);
        }
        verifyDoctype("root SYSTEM 'sys' [\r%a;\r\n%b;\n]", "null|sys|\n%a;\n%b;\n");
        for (int i = 0; i < 4; ++i) {
            String subset = "    ".substring(0, i) + repeatToLength("<!--"+MULTI+"-->", LONG_TEXT);
            verifyDoctype("root SYSTEM 'sys' ["+subset+"]", "null|sys|"+subset);
        }
    }

    private void verifyDoctype(String decl, String exp) throws Exception {
        verifyEvents("<!DOCTYPE "+decl+"><root/>", "D[root|"+exp+"]<root></root>", "D[root]<root></root>");
    }

    @Test
    public void testSpaceOutsideRoot() throws Exception
    {
        for (String ws : new String[] { " ", "\n", "\r", "\r\n", " \r\n\t\r \n" }) {
            verifyEvents("<?xml version='1.0'?>"+ws+"<!DOCTYPE root SYSTEM 's' []>"+ws+"<!--a-->"+ws+"<?b c?>"+ws+"<root/>"
                    +ws+"<!--d-->"+ws+"<?e f?>"+ws,
                    "D[root|null|s|]#[a]?[b|c]<root></root>#[d]?[e|f]",
                    "D[root]#[]?[b]<root></root>#[]?[e]");
        }
    }

    /*
    /**********************************************************************
    /* Helper methods
    /**********************************************************************
     */

    // For documents with no textual content
    private void verifyRoot(String xml, String exp) throws Exception {
        verifyEvents(xml, exp, exp);
    }

    private static String repeatToLength(String str, int length) {
        return repeat(str, length / str.length());
    }

    private static String repeat(String str, int count)
    {
        StringBuilder sb = new StringBuilder(str.length() * count);
        while (--count >= 0) {
            sb.append(str);
        }
        return sb.toString();
    }
}

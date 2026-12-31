package util;

import org.junit.jupiter.api.Test;

import com.fasterxml.aalto.in.ReaderConfig;
import com.fasterxml.aalto.util.TextBuilder;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class TestTextBuilder extends base.BaseTestCase
{
    // Single-character appends need to work across segment boundaries
    @Test
    public void testAppendCharAcrossSegments()
    {
        TextBuilder tb = TextBuilder.createRecyclableBuffer(new ReaderConfig());
        tb.resetWithEmpty();
        StringBuilder exp = new StringBuilder();
        for (int i = 0; i < 20000; ++i) {
            char c = (char) ('a' + (i % 26));
            tb.append(c);
            exp.append(c);
        }
        assertEquals(exp.toString(), tb.contentsAsString());
        tb.recycle(true);
    }
}

package stream;

import java.io.ByteArrayInputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;

import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.junit.jupiter.api.Test;

import com.fasterxml.aalto.UncheckedStreamException;
import com.fasterxml.aalto.stax.InputFactoryImpl;

import static org.junit.jupiter.api.Assertions.assertThrows;

public class InvalidCharInPITest extends base.BaseTestCase
{
    @Test
    public void testControlChars() throws Exception
    {
        for (String xml : new String[] { "<root><?pi a\u0001?></root>", "<!DOCTYPE root [<?pi a\u0001?>]><root/>" }) {
            for (boolean skip : new boolean[] { false, true }) {
                _verifyFails(new InputFactoryImpl().createXMLStreamReader(new StringReader(xml)), skip);
                _verifyFails(new InputFactoryImpl().createXMLStreamReader(
                        new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))), skip);
            }
        }
    }

    private void _verifyFails(XMLStreamReader sr, boolean skip)
    {
        XMLStreamException e = assertThrows(XMLStreamException.class, () -> {
            try {
                while (sr.hasNext()) {
                    int type = sr.next();
                    if (!skip && type == PROCESSING_INSTRUCTION) {
                        sr.getPIData();
                    } else if (!skip && type == DTD) {
                        sr.getText();
                    }
                }
            } catch (UncheckedStreamException e2) { // from lazy parsing
                throw e2.getCause();
            }
        });
        verifyException(e, "Illegal XML character");
    }
}

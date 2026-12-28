package com.divudi.core.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
class OrganismNameFormatterTest {

    @Test
    void keepsBoldItalicAndUnderline() {
        assertEquals("<em>Escherichia coli</em> isolated",
                OrganismNameFormatter.toHtml("<p><em>Escherichia coli</em> isolated</p>"));
        assertEquals("<em>E. coli</em> <strong>(ESBL)</strong>",
                OrganismNameFormatter.toHtml("<p><i>E. coli</i>&nbsp;<strong style=\"color:red\">(ESBL)</strong></p>"));
    }

    @Test
    void keepsCombinedFormatsAndDropsColours() {
        assertEquals("<strong><em><u>E. coli</u></em></strong> x",
                OrganismNameFormatter.toHtml("<p><b><i><u>E. coli</u></i></b> <span style=\"color:red\">x</span></p>"));
        assertEquals("E. coli x",
                OrganismNameFormatter.toPlainText("<strong><em><u>E. coli</u></em></strong> x"));
    }

    @Test
    void tellsFormattedNamesFromPlainNames() {
        assertTrue(OrganismNameFormatter.isFormatted("<p>A <u>B</u></p>"));
        assertFalse(OrganismNameFormatter.isFormatted("<p>A &lt;u&gt; B</p>"));
        assertFalse(OrganismNameFormatter.isFormatted(null));
    }

    @Test
    void oldPlainNamesStayTheSame() {
        assertEquals("Escherichia coli", OrganismNameFormatter.toHtml(" Escherichia coli "));
        assertEquals("Coliform > 10", OrganismNameFormatter.toPlainText("Coliform > 10"));
        assertEquals("A & B", OrganismNameFormatter.toPlainText("A & B"));
    }

    @Test
    void cleaningTwiceGivesTheSameName() {
        String once = OrganismNameFormatter.toHtml("<p>A &amp; <em>B</em> &lt; 5</p>");
        assertEquals(once, OrganismNameFormatter.toHtml(once));
        assertEquals("A & B < 5", OrganismNameFormatter.toPlainText(once));
    }

    @Test
    void linesBecomeOneLine() {
        assertEquals("Klebsiella pneumoniae",
                OrganismNameFormatter.toHtml("<p>Klebsiella</p><p>pneumoniae</p>"));
    }

    @Test
    void emptyEditorGivesAnEmptyName() {
        assertEquals("", OrganismNameFormatter.toHtml(null));
        assertEquals("", OrganismNameFormatter.toHtml("<p><br></p>"));
        assertEquals("", OrganismNameFormatter.toHtml("<p><strong><em> &nbsp;</em></strong></p>"));
    }

    @Test
    void dropsScriptsAndAttributes() {
        assertEquals("<em>E. coli</em>",
                OrganismNameFormatter.toHtml("<em onclick=\"x()\">E. coli</em><script>x()</script><img src=x onerror=x()>"));
    }
}

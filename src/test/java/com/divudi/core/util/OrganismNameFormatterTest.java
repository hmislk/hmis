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
                OrganismNameFormatter.toPlainText("<p><strong><em><u>E. coli</u></em></strong> x</p>"));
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
    void oldNamesWithTagLikeOrEncodedTextAreShownAsTyped() {
        assertEquals("E. coli &lt;ESBL&gt;", OrganismNameFormatter.toHtml("E. coli <ESBL>"));
        assertEquals("E. coli <ESBL>", OrganismNameFormatter.toPlainText("E. coli <ESBL>"));
        assertEquals("E. coli &lt;ESBL&gt;", OrganismNameFormatter.toPlainText("E. coli &lt;ESBL&gt;"));
        assertFalse(OrganismNameFormatter.isFormatted("E. coli <em>x</em>"));
    }

    @Test
    void editingAndSavingAgainKeepsTheName() {
        for (String name : new String[]{"Escherichia coli", "E. coli <ESBL>", "A &amp; B",
            "<p>A &amp; <em>B</em> &lt; 5</p>", "<p>E. coli &lt;ESBL&gt;</p>"}) {
            String stored = OrganismNameFormatter.toStored(name);
            assertEquals(stored, OrganismNameFormatter.toStored(stored));
            assertEquals(stored, OrganismNameFormatter.toStored(OrganismNameFormatter.toEditor(name)));
            assertEquals(OrganismNameFormatter.toHtml(name), OrganismNameFormatter.toHtml(stored));
        }
    }

    @Test
    void namesWithoutFormatAreSavedAsPlainText() {
        assertEquals("Escherichia coli", OrganismNameFormatter.toStored("<p>Escherichia coli</p>"));
        assertEquals("<p><em>E. coli</em> x</p>", OrganismNameFormatter.toStored("<p><i>E. coli</i> x</p>"));
        assertEquals("", OrganismNameFormatter.toStored("<p><br></p>"));
        assertEquals("", OrganismNameFormatter.toEditor(null));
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
                OrganismNameFormatter.toHtml("<p><em onclick=\"x()\">E. coli</em><script>x()</script><img src=x onerror=x()></p>"));
    }
}

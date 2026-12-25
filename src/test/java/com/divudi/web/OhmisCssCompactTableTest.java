package com.divudi.web;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies shared compact datatable rules in ohmis.css for #26895.
 */
class OhmisCssCompactTableTest {

    @Test
    void ohmisCssStylesPDatatableSmAndHasBalancedBraces() throws Exception {
        String css = new String(
                Files.readAllBytes(Paths.get("src/main/webapp/resources/css/ohmis.css")),
                StandardCharsets.UTF_8);

        assertTrue(css.contains("body .ui-datatable.p-datatable-sm thead > tr > th"));
        assertTrue(css.contains("body .ui-datatable.p-datatable-sm .ui-datatable-data > tr > td"));
        assertTrue(css.contains("body .ui-datatable.p-datatable-sm tfoot > tr > td"));
        assertTrue(css.contains("body .ui-datatable.p-datatable-sm .ui-datatable-scrollable-theadclone > tr > th"));
        assertTrue(css.contains("padding: 0.5rem 0.5rem;"));

        int depth = 0;
        for (int i = 0; i < css.length(); i++) {
            char c = css.charAt(i);
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                assertTrue(depth >= 0, "Unexpected closing brace at index " + i);
            }
        }
        assertEquals(0, depth, "Unclosed CSS braces in ohmis.css");
    }
}

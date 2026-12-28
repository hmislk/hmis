package com.divudi.core.util;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.safety.Safelist;

/**
 * Organism names of Microbiology reports are typed in a rich text editor so
 * that chosen words can be bold, italic or underlined. Only these are kept;
 * every other tag is dropped, because the pages show the name with
 * escape="false".
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
public final class OrganismNameFormatter {

    private OrganismNameFormatter() {
    }

    /**
     * The name as one line of HTML that holds only text and strong, em and u
     * tags. Names saved before the editor was added are plain text and stay the same.
     */
    public static String toHtml(String name) {
        if (name == null) {
            return "";
        }
        Document doc = Jsoup.parseBodyFragment(name);
        doc.outputSettings().prettyPrint(false);
        // Separate lines must not join into one word
        doc.select("p, div, li, br").after(" ");
        doc.select("i").tagName("em");
        doc.select("b").tagName("strong");
        String html = Jsoup.clean(doc.body().html(), "", Safelist.none().addTags("strong", "em", "u"),
                new Document.OutputSettings().prettyPrint(false));
        html = html.replace("&nbsp;", " ").replaceAll("\\s+", " ");
        // Remove tags with nothing inside; repeat for nested ones
        String before;
        do {
            before = html;
            html = html.replaceAll("<(strong|em|u)>( ?)</\\1>", "$2");
        } while (!html.equals(before));
        return html.replaceAll("\\s+", " ").trim();
    }

    /**
     * True when staff formatted at least one word of the name.
     */
    public static boolean isFormatted(String name) {
        return toHtml(name).matches(".*<(strong|em|u)>.*");
    }

    /**
     * The name without any formatting, for messages and comparisons.
     */
    public static String toPlainText(String name) {
        return Jsoup.parseBodyFragment(toHtml(name)).text().trim();
    }
}

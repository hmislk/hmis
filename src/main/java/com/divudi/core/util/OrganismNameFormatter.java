package com.divudi.core.util;

import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.safety.Safelist;

/**
 * Organism names of Microbiology reports are typed in a rich text editor so
 * that chosen words can be bold, italic or underlined. Only these are kept;
 * every other tag is dropped, because the pages show the name with
 * escape="false".
 *
 * The editor always gives a block such as &lt;p&gt;...&lt;/p&gt;. A name that does not
 * start with a block is plain text (names saved before the editor was added,
 * and names typed in a plain text box), so its characters are shown as typed.
 *
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
public final class OrganismNameFormatter {

    private static final Pattern EDITOR_TEXT = Pattern.compile(
            "^\\s*<(p|h[1-6]|ol|ul|blockquote|pre)(\\s[^>]*)?>.*", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);

    private OrganismNameFormatter() {
    }

    /**
     * The name as one line of HTML that holds only text and strong, em and u
     * tags. Only for display: use toStored to save a name.
     */
    public static String toHtml(String name) {
        if (name == null) {
            return "";
        }
        if (!EDITOR_TEXT.matcher(name).matches()) {
            return name.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                    .replaceAll("\\s+", " ").trim();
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
     * The name as it is saved: plain text when that is enough, otherwise a
     * paragraph, so that it is read back as editor text.
     */
    public static String toStored(String name) {
        String html = toHtml(name);
        return html.contains("<") || html.contains("&") ? "<p>" + html + "</p>" : html;
    }

    /**
     * The name to open in the text editor.
     */
    public static String toEditor(String name) {
        String html = toHtml(name);
        return html.isEmpty() ? "" : "<p>" + html + "</p>";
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

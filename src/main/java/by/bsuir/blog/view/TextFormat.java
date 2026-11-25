package by.bsuir.blog.view;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns the plain text of a post or comment into HTML for the views (the EL function
 * {@code blog:paragraphs}). The text is escaped first, so whatever it contains is shown as typed and
 * never interpreted as markup.
 */
public final class TextFormat {

    private TextFormat() {
    }

    /**
     * The text as HTML paragraphs: blank lines separate paragraphs, each a {@code <p>} element, and a
     * single line break inside a paragraph becomes {@code <br>}. Every character that means something
     * in HTML is escaped. Windows and old Mac line endings count as line breaks; whitespace at the start
     * and end of each paragraph is dropped. Null or blank text gives an empty string.
     */
    public static String paragraphs(String text) {
        if (text == null) {
            return "";
        }
        String normalized = text.replace("\r\n", "\n").replace('\r', '\n');
        List<String> paragraphs = new ArrayList<>();
        // a line holding only whitespace counts as blank
        for (String block : normalized.split("\n[ \t\f\u000B]*\n")) {
            String trimmed = block.trim();
            if (!trimmed.isEmpty()) {
                paragraphs.add("<p>" + escape(trimmed).replace("\n", "<br>\n") + "</p>");
            }
        }
        return String.join("\n", paragraphs);
    }

    /** The text with {@code & < > " '} replaced by character references */
    public static String escape(String text) {
        StringBuilder html = new StringBuilder(text.length() + 16);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
            case '&':
                html.append("&amp;");
                break;
            case '<':
                html.append("&lt;");
                break;
            case '>':
                html.append("&gt;");
                break;
            case '"':
                html.append("&#34;");
                break;
            case '\'':
                html.append("&#39;");
                break;
            default:
                html.append(c);
            }
        }
        return html.toString();
    }
}

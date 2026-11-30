package by.bsuir.blog.view;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * The text of the about page in each language: Markdown files on the class path,
 * {@code about/about_en.md} and {@code about/about_ru.md} (in {@code src/main/resources}), read once
 * when the application starts. The page prints the text with {@code blog:markdown}, like a post, so
 * it has the same escaping and link rules; {@code #} headings are {@code <h2>} under the page's
 * {@code <h1>}.
 * <p>
 * A file per language, not the message bundles: the text is several paragraphs with headings and
 * links, which Markdown writes as they read and a properties value would need on one line with
 * escapes. It is edited in the source, not in the admin area.
 */
public final class AboutText {

    /** The languages there is a text for; the first is the one for any other language */
    private static final String[] LANGUAGES = { "en", "ru" };

    private final Map<String, String> texts;

    /** The texts by language ({@code en}, {@code ru}); for tests */
    public AboutText(Map<String, String> texts) {
        this.texts = Collections.unmodifiableMap(new HashMap<>(texts));
    }

    /**
     * Reads the texts from the class path
     *
     * @throws IllegalStateException
     *             if a file is missing or cannot be read: the application does not start without them
     */
    public static AboutText fromClassPath() {
        Map<String, String> texts = new HashMap<>();
        for (String language : LANGUAGES) {
            String resource = "about/about_" + language + ".md";
            try (InputStream in = AboutText.class.getClassLoader().getResourceAsStream(resource)) {
                if (in == null) {
                    throw new IllegalStateException("No " + resource + " on the class path");
                }
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                int n;
                while ((n = in.read(buffer)) != -1) {
                    out.write(buffer, 0, n);
                }
                texts.put(language, new String(out.toByteArray(), StandardCharsets.UTF_8));
            } catch (IOException e) {
                throw new IllegalStateException("Cannot read " + resource, e);
            }
        }
        return new AboutText(texts);
    }

    /** The Markdown text in {@code language}, the English one for a language without its own */
    public String in(String language) {
        String text = this.texts.get(language);
        return text != null ? text : this.texts.get(LANGUAGES[0]);
    }
}

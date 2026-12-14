package by.bsuir.blog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.PropertyResourceBundle;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.view.Plural;

/**
 * Checks Blog-messages_en and Blog-messages_ru against each other and against the keys used in the
 * views and the Java code (a missing key renders as ???blog.key??? in the page), and that the views
 * print no text of their own that a reader would see untranslated.
 */
class MessageBundlesTest {

    private static final String EN = "Blog-messages_en.properties";
    private static final String RU = "Blog-messages_ru.properties";

    /** fmt:message key="blog.x" or key='blog.x.y'; keys taken from EL expressions are not checked */
    private static final Pattern VIEW_KEY = Pattern.compile("key\\s*=\\s*[\"'](blog(\\.[A-Za-z]+)+)[\"']");
    /** the base of a plural message, blog:plural('blog.x', n, lang), whose forms are blog.x.one, .few and .many */
    private static final Pattern PLURAL_BASE = Pattern.compile("blog:plural\\(\\s*'(blog(\\.[A-Za-z]+)+)'");
    /** a message key passed from Java code, e.g. as a request attribute */
    private static final Pattern JAVA_KEY = Pattern.compile("\"(blog(\\.[A-Za-z]+)+)\"");

    private static byte[] read(String resource) throws IOException {
        try (InputStream in = MessageBundlesTest.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(in, resource);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int n;
            while ((n = in.read(buffer)) != -1) {
                out.write(buffer, 0, n);
            }
            return out.toByteArray();
        }
    }

    /**
     * The bundle as ResourceBundle.getBundle (and so fmt:message) reads it: PropertyResourceBundle,
     * which decodes UTF-8 since Java 9 (Properties.load(InputStream) would still decode ISO-8859-1)
     */
    private static Properties load(String resource) throws IOException {
        PropertyResourceBundle bundle;
        try (InputStream in = MessageBundlesTest.class.getClassLoader().getResourceAsStream(resource)) {
            bundle = new PropertyResourceBundle(in);
        }
        Properties properties = new Properties();
        for (String key : bundle.keySet()) {
            properties.setProperty(key, bundle.getString(key));
        }
        return properties;
    }

    private static Set<String> keysUsedIn(Path root, String suffixes, Pattern pattern) throws IOException {
        Set<String> keys = new TreeSet<>();
        List<Path> files;
        try (Stream<Path> paths = Files.walk(root)) {
            files = paths.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().matches(".*\\.(" + suffixes + ")"))
                    .collect(Collectors.toList());
        }
        for (Path file : files) {
            Matcher m = pattern.matcher(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
            while (m.find()) {
                keys.add(m.group(1));
            }
        }
        return keys;
    }

    @Test
    void testBundlesHaveTheSameKeys() throws IOException {
        assertEquals(new TreeSet<>(load(EN).stringPropertyNames()), new TreeSet<>(load(RU).stringPropertyNames()));
    }

    /**
     * The bundles are UTF-8 and write every character as itself. PropertyResourceBundle silently
     * falls back to ISO-8859-1 for a file that is not valid UTF-8, which would garble all of its
     * Cyrillic, so an invalid byte must fail here rather than in the page.
     */
    @Test
    void testBundlesAreUtf8WithoutEscapes() throws IOException {
        for (String resource : new String[] { EN, RU }) {
            byte[] bytes = read(resource);
            String text;
            try {
                text = StandardCharsets.UTF_8.newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(bytes))
                        .toString();
            } catch (CharacterCodingException e) {
                throw new AssertionError(resource + " is not valid UTF-8", e);
            }
            assertFalse(text.startsWith("\uFEFF"), resource + " starts with a byte order mark");
            assertFalse(text.contains("\\u"), resource + ": write the character itself, not a \\uXXXX escape");
        }
    }

    @Test
    void testRussianTextIsReadAsUtf8() {
        assertEquals("Войти", ResourceBundle.getBundle("Blog-messages", Locale.forLanguageTag("ru")).getString("blog.login"));
        assertEquals("Results for “{0}”: {1}",
                ResourceBundle.getBundle("Blog-messages", Locale.ENGLISH).getString("blog.searchresults"));
    }

    @Test
    void testEveryKeyUsedExistsInBothBundles() throws IOException {
        Set<String> used = keysUsedIn(Paths.get("src", "main", "webapp"), "jsp|jspf|tag", VIEW_KEY);
        assertFalse(used.isEmpty(), "no keys found; is the working directory the project directory?");
        used.addAll(keysUsedIn(Paths.get("src", "main", "java"), "java", JAVA_KEY));
        Set<String> plurals = keysUsedIn(Paths.get("src", "main", "webapp"), "jsp|jspf|tag", PLURAL_BASE);
        assertFalse(plurals.isEmpty(), "no plural messages found");
        for (String base : plurals) {
            // every form in both bundles, also those a language does not use (English has no "few")
            for (String form : new String[] { Plural.ONE, Plural.FEW, Plural.MANY }) {
                used.add(base + "." + form);
            }
        }

        Properties en = load(EN);
        Properties ru = load(RU);
        List<String> missing = new ArrayList<>();
        for (String key : used) {
            if (!en.containsKey(key)) {
                missing.add(key + " (en)");
            }
            if (!ru.containsKey(key)) {
                missing.add(key + " (ru)");
            }
        }
        assertEquals(new ArrayList<String>(), missing);
    }

    /** JSP comments and directives, which never reach the page */
    private static final Pattern JSP_COMMENT_OR_DIRECTIVE = Pattern.compile("<%--.*?--%>|<%@.*?%>", Pattern.DOTALL);
    /** An EL expression; what it prints comes from the model or the bundles */
    private static final Pattern EL = Pattern.compile("\\$\\{[^}]*\\}");
    /** The page title given to the layout tag */
    private static final Pattern PAGE_TITLE = Pattern.compile("\\bhtmlTitle\\s*=\\s*(\"[^\"]*\"|'[^']*')");
    /** An HTML attribute that the reader sees */
    private static final Pattern VISIBLE_ATTRIBUTE = Pattern.compile(
            "\\b(placeholder|title|alt|aria-label)\\s*=\\s*(\"[^\"]*\"|'[^']*')");
    /** A button made of an input, whose value is its label */
    private static final Pattern INPUT_BUTTON = Pattern.compile(
            "<input[^>]*type=\"(submit|button|reset)\"[^>]*>");
    private static final Pattern VALUE = Pattern.compile("\\bvalue\\s*=\\s*(\"[^\"]*\"|'[^']*')");
    /** A JSTL, tag-file or standard action, opening, closing or empty */
    private static final Pattern ACTION = Pattern.compile("</?(c|fmt|fn|template|format|jsp):[^>]*>");
    private static final Pattern HTML_TAG = Pattern.compile("<[^>]*>");
    private static final Pattern ENTITY = Pattern.compile("&#?\\w+;");
    private static final Pattern LETTER = Pattern.compile("\\p{L}");

    /**
     * Fails on letters a view prints itself: text between HTML elements, and the literal value of a
     * placeholder, title, alt or aria-label attribute, of a button's value or of the layout tag's
     * htmlTitle. Letters inside EL, JSTL and tag-file actions and HTML tag names and other attributes
     * are not text. This is a heuristic: it does not see text that a scriptlet or a quoted EL string
     * prints, and it would miss a literal in an attribute it does not list.
     */
    @Test
    void testViewsHaveNoHardcodedText() throws IOException {
        List<String> found = new ArrayList<>();
        List<Path> files;
        try (Stream<Path> paths = Files.walk(Paths.get("src", "main", "webapp"))) {
            files = paths.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().matches(".*\\.(jsp|jspf|tag)"))
                    .collect(Collectors.toList());
        }
        assertFalse(files.isEmpty(), "no views found; is the working directory the project directory?");
        for (Path file : files) {
            String view = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            view = JSP_COMMENT_OR_DIRECTIVE.matcher(view).replaceAll("");
            view = EL.matcher(view).replaceAll("");
            // the layout tag's title is an attribute of an action, which is removed next
            literals(file, PAGE_TITLE.matcher(view), 1, found);
            // also the actions inside attribute values, e.g. placeholder="<fmt:message key='...' />"
            view = ACTION.matcher(view).replaceAll("");
            literals(file, VISIBLE_ATTRIBUTE.matcher(view), 2, found);
            Matcher button = INPUT_BUTTON.matcher(view);
            while (button.find()) {
                literals(file, VALUE.matcher(button.group()), 1, found);
            }
            String text = HTML_TAG.matcher(view).replaceAll("\n");
            text = ENTITY.matcher(text).replaceAll("");
            for (String line : text.split("\n")) {
                if (LETTER.matcher(line).find()) {
                    found.add(file.getFileName() + ": text \"" + line.trim() + "\"");
                }
            }
        }
        assertEquals(new ArrayList<String>(), found, "move these strings into the message bundles");
    }

    private static void literals(Path file, Matcher attributes, int group, List<String> found) {
        while (attributes.find()) {
            if (LETTER.matcher(attributes.group(group)).find()) {
                found.add(file.getFileName() + ": attribute " + attributes.group());
            }
        }
    }

}

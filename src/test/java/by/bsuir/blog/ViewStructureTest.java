package by.bsuir.blog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * Checks the views' page skeleton and the accessibility rules that can be read from their source:
 * one {@code <h1>} on every page, whatever branch renders; the landmarks, skip link and viewport;
 * a label for every form control, and "(required)" in the label of a required one; no inline style;
 * no font or other resource from a third-party server. The pages are read with their static
 * includes expanded. In the style of {@link MessageBundlesTest}: a heuristic over the source, not a
 * browser (the rendered pages were checked with axe-core, see doc/features.md N6).
 */
class ViewStructureTest {

    private static final Path WEBAPP = Paths.get("src", "main", "webapp");
    private static final Path PAGES = WEBAPP.resolve(Paths.get("WEB-INF", "pages"));

    private static final Pattern JSP_COMMENT = Pattern.compile("<%--.*?--%>", Pattern.DOTALL);
    private static final Pattern INCLUDE = Pattern.compile("<%@\\s*include\\s+file=\"([^\"]+)\"\\s*%>");
    private static final Pattern H1 = Pattern.compile("<h1\\b");
    /** A c:choose without another c:choose inside */
    private static final Pattern INNER_CHOOSE = Pattern.compile(
            "<c:choose>((?:(?!<c:choose>).)*?)</c:choose>", Pattern.DOTALL);
    private static final Pattern BRANCH = Pattern.compile(
            "<c:(when|otherwise)\\b[^>]*>(.*?)</c:\\1>", Pattern.DOTALL);
    private static final Pattern CONTROL = Pattern.compile("<(input|select|textarea)\\b[^>]*>");
    private static final Pattern TYPE = Pattern.compile("\\btype=\"([a-z-]+)\"");
    private static final Pattern ID = Pattern.compile("\\bid=\"([^\"]+)\"");
    /** An empty action such as c:out or fmt:message, which can sit inside an attribute value */
    private static final Pattern EMPTY_ACTION = Pattern.compile("<(c|fmt):[a-zA-Z]+[^<>]*/>");

    private static String read(Path file) throws IOException {
        return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
    }

    /** The view with its comments removed and its static includes expanded, recursively */
    private static String expanded(Path file) throws IOException {
        String view = JSP_COMMENT.matcher(read(file)).replaceAll("");
        Matcher include = INCLUDE.matcher(view);
        StringBuffer out = new StringBuffer();
        while (include.find()) {
            Path included = WEBAPP.resolve(include.group(1).substring(1));
            include.appendReplacement(out, Matcher.quoteReplacement(expanded(included)));
        }
        include.appendTail(out);
        return out.toString();
    }

    /** The view expanded, with the actions inside attribute values replaced, so that a tag ends at its own '>' */
    private static String markup(Path file) throws IOException {
        return EMPTY_ACTION.matcher(expanded(file)).replaceAll("x");
    }

    /** The views under WEB-INF/pages */
    private static List<Path> pages() throws IOException {
        try (Stream<Path> paths = Files.list(PAGES)) {
            List<Path> pages = paths.filter(p -> p.toString().endsWith(".jsp")).sorted().collect(Collectors.toList());
            assertFalse(pages.isEmpty(), "no pages found; is the working directory the project directory?");
            return pages;
        }
    }

    /** Every view of the web application: pages, fragments, tag files */
    private static List<Path> views() throws IOException {
        try (Stream<Path> paths = Files.walk(WEBAPP)) {
            return paths.filter(p -> p.toString().matches(".*\\.(jsp|jspf|tag)$")).sorted().collect(Collectors.toList());
        }
    }

    /**
     * The number of h1 elements on the path through every c:choose that has the fewest (if most is
     * false) or the most of them. A c:choose without c:otherwise may render none of its branches.
     */
    static int headingsOnPath(String view, boolean most) {
        String text = view;
        Matcher choose = INNER_CHOOSE.matcher(text);
        while (choose.find()) {
            String body = choose.group(1);
            Matcher branch = BRANCH.matcher(body);
            String chosen = null;
            int chosenCount = 0;
            while (branch.find()) {
                int count = count(H1, branch.group(2));
                if (chosen == null || (most ? count > chosenCount : count < chosenCount)) {
                    chosen = branch.group(2);
                    chosenCount = count;
                }
            }
            if (chosen == null || (!most && !body.contains("<c:otherwise>"))) {
                chosen = "";
            }
            text = text.substring(0, choose.start()) + chosen + text.substring(choose.end());
            choose = INNER_CHOOSE.matcher(text);
        }
        return count(H1, text);
    }

    private static int count(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        int n = 0;
        while (m.find()) {
            n++;
        }
        return n;
    }

    @Test
    void testHeadingCountFollowsTheBranches() {
        assertEquals(1, headingsOnPath("<c:choose><c:when test=\"a\"><h1>A</h1></c:when>"
                + "<c:otherwise><h1>B</h1></c:otherwise></c:choose>", true));
        assertEquals(1, headingsOnPath("<c:choose><c:when test=\"a\"><h1>A</h1></c:when>"
                + "<c:otherwise><h1>B</h1></c:otherwise></c:choose>", false));
        assertEquals(0, headingsOnPath("<c:choose><c:when test=\"a\"><h1>A</h1></c:when></c:choose>", false));
        assertEquals(2, headingsOnPath("<h1>A</h1><c:choose><c:when test=\"a\"><h1>B</h1></c:when>"
                + "<c:otherwise></c:otherwise></c:choose>", true));
    }

    @Test
    void testEveryPageHasExactlyOneH1() throws IOException {
        Path layout = WEBAPP.resolve(Paths.get("WEB-INF", "tags", "template", "base.tag"));
        assertEquals(0, count(H1, expanded(layout)), "the layout must leave the <h1> to the page");
        List<String> wrong = new ArrayList<>();
        for (Path page : pages()) {
            String view = expanded(page);
            int fewest = headingsOnPath(view, false);
            int most = headingsOnPath(view, true);
            if (fewest != 1 || most != 1) {
                wrong.add(page.getFileName() + ": " + fewest + " to " + most + " <h1>");
            }
        }
        assertEquals(new ArrayList<String>(), wrong);
    }

    @Test
    void testTheLayoutHasTheLandmarksSkipLinkAndViewport() throws IOException {
        String layout = expanded(WEBAPP.resolve(Paths.get("WEB-INF", "tags", "template", "base.tag")));
        for (String part : new String[] { "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">",
                "class=\"skip-link\" href=\"#main\"", "<header", "<nav", "<main id=\"main\"", "<footer" }) {
            assertTrue(layout.contains(part), "base.tag lacks " + part);
        }
        assertTrue(layout.indexOf("skip-link") < layout.indexOf("<header"), "the skip link comes first");
    }

    /** A page without the layout (log-in, sign-up) builds the same head, skip link and <main> itself */
    @Test
    void testEveryPageUsesTheLayoutOrTheSameSkeleton() throws IOException {
        List<String> wrong = new ArrayList<>();
        for (Path page : pages()) {
            String view = expanded(page);
            if (view.contains("<template:base")) {
                continue;
            }
            for (String part : new String[] { "<html lang=\"${pageLang}\">", "name=\"viewport\"",
                    "class=\"skip-link\" href=\"#main\"", "<main id=\"main\"" }) {
                if (!view.contains(part)) {
                    wrong.add(page.getFileName() + " lacks " + part);
                }
            }
        }
        assertEquals(new ArrayList<String>(), wrong);
    }

    @Test
    void testEveryFormControlHasALabel() throws IOException {
        List<String> unlabelled = new ArrayList<>();
        for (Path file : views()) {
            String view = markup(file);
            Matcher control = CONTROL.matcher(view);
            while (control.find()) {
                String tag = control.group();
                Matcher type = TYPE.matcher(tag);
                if (type.find() && type.group(1).matches("hidden|submit|button|reset")) {
                    continue;
                }
                if (tag.contains("aria-label=") || tag.contains("aria-labelledby=")) {
                    continue;
                }
                Matcher id = ID.matcher(tag);
                if (!id.find() || !view.contains("<label for=\"" + id.group(1) + "\"")) {
                    unlabelled.add(file.getFileName() + ": " + tag.replaceAll("\\s+", " "));
                }
            }
        }
        assertEquals(new ArrayList<String>(), unlabelled, "give these a <label for> (or an aria-label)");
    }

    /** "(required)" next to the visible label of every required field */
    @Test
    void testRequiredFieldsAreMarkedInTheirLabel() throws IOException {
        List<String> unmarked = new ArrayList<>();
        for (Path file : views()) {
            String view = markup(file);
            Matcher control = CONTROL.matcher(view);
            while (control.find()) {
                String tag = control.group();
                Matcher id = ID.matcher(tag);
                if (!tag.matches("(?s).*\\srequired[\\s>].*") || !id.find()) {
                    continue;
                }
                int label = view.indexOf("<label for=\"" + id.group(1) + "\"");
                if (label < 0) {
                    // labelled by aria-label inside a table row, which has no visible label to mark
                    continue;
                }
                String labelElement = view.substring(label, view.indexOf("</label>", label));
                if (!labelElement.contains("required-mark")) {
                    unmarked.add(file.getFileName() + ": " + id.group(1));
                }
            }
        }
        assertEquals(new ArrayList<String>(), unmarked);
    }

    @Test
    void testViewsHaveNoInlineStyles() throws IOException {
        List<String> styled = new ArrayList<>();
        for (Path file : views()) {
            if (Pattern.compile("\\sstyle\\s*=|<style\\b").matcher(JSP_COMMENT.matcher(read(file)).replaceAll("")).find()) {
                styled.add(file.getFileName().toString());
            }
        }
        assertEquals(new ArrayList<String>(), styled, "styles belong in css/main.css or css/login.css");
    }

    /** The font and everything else are served by the application: no page calls a third-party server */
    @Test
    void testNothingIsLoadedFromAnotherServer() throws IOException {
        List<String> remote = new ArrayList<>();
        try (Stream<Path> paths = Files.walk(WEBAPP)) {
            for (Path file : paths.filter(p -> p.toString().matches(".*\\.(jsp|jspf|tag|css)$")).collect(Collectors.toList())) {
                String text = read(file);
                if (text.contains("fonts.googleapis.com") || text.contains("fonts.gstatic.com")
                        || Pattern.compile("(src|href)=\"https?://|url\\(['\"]?https?://|@import").matcher(text).find()) {
                    remote.add(file.getFileName().toString());
                }
            }
        }
        assertEquals(new ArrayList<String>(), remote);
        assertTrue(Files.isRegularFile(WEBAPP.resolve(Paths.get("fonts", "roboto-slab", "LICENSE.txt"))),
                "the font's licence goes with it");
    }
}

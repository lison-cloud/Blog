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
import java.util.Arrays;
import java.util.Collections;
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

    /** The body of a c:forEach: what a page repeats, once per post, comment, user, category or tag */
    private static final Pattern FOR_EACH = Pattern.compile("<c:forEach\\b[^>]*>(.*?)</c:forEach>", Pattern.DOTALL);
    /** An escaped variable, as an aria-label made from the item prints it */
    private static final Pattern ESCAPED_VARIABLE = Pattern.compile("<c:out value='\\$\\{([^}]+)\\}' />");
    private static final Pattern MESSAGE = Pattern.compile("<fmt:message\\b[^<>]*/>");
    /** A c:url, either empty ({@code <c:url value='...' />}) or with its c:param children */
    private static final Pattern URL = Pattern.compile("<c:url\\b[^>]*?/>|<c:url\\b[^>]*>(.*?)</c:url>", Pattern.DOTALL);
    private static final Pattern ACTION_PARAM = Pattern.compile("<c:param name='action' value='([a-zA-Z]+)' />");
    /** A button, a select or a text field, up to the end of its start tag */
    private static final Pattern ROW_CONTROL = Pattern.compile(
            "<(button|select)\\b[^>]*>|<input\\b[^>]*type=\"text\"[^>]*>");
    /** A link whose whole text is one message, which is the same for every item it is repeated for */
    private static final Pattern FIXED_TEXT_LINK = Pattern.compile("<a\\b([^>]*)>\\s*MESSAGE\\s*</a>");
    /** An aria-label made from the item: an escaped variable, e.g. a message with the item's name as a parameter */
    private static final Pattern ITEM_LABEL = Pattern.compile("aria-label=\"@\\{[^}]+\\}\"");
    private static final Pattern ARIA_LABEL = Pattern.compile("aria-label=\"((?:<[^>]*>|[^\"<])*)\"");

    /**
     * The view's markup with its actions simplified so that a tag ends at its own '>': an escaped
     * variable becomes @{name}, a message MESSAGE, a URL URL:action (its action parameter), and any
     * other empty action x
     */
    static String simplified(String view) {
        String text = ESCAPED_VARIABLE.matcher(view).replaceAll("@{$1}");
        text = MESSAGE.matcher(text).replaceAll("MESSAGE");
        text = URL.matcher(text).replaceAll(url -> {
            Matcher action = ACTION_PARAM.matcher(url.group(1) == null ? "" : url.group(1));
            return "URL:" + (action.find() ? action.group(1) : "");
        });
        return EMPTY_ACTION.matcher(text).replaceAll("x");
    }

    /** The controls of the text that do not name their item, as found by {@link #ROW_CONTROL} and {@link #FIXED_TEXT_LINK} */
    static List<String> unnamedControls(String simplified) {
        List<String> unnamed = new ArrayList<>();
        Matcher control = ROW_CONTROL.matcher(simplified);
        while (control.find()) {
            if (!ITEM_LABEL.matcher(control.group()).find()) {
                unnamed.add(control.group().replaceAll("\\s+", " "));
            }
        }
        Matcher link = FIXED_TEXT_LINK.matcher(simplified);
        while (link.find()) {
            if (!ITEM_LABEL.matcher(link.group(1)).find()) {
                unnamed.add(link.group().replaceAll("\\s+", " "));
            }
        }
        return unnamed;
    }

    /**
     * Review B13: a control repeated for every item of a list (inside c:forEach), and the post's own
     * Edit and Delete links, must say in their accessible name which item they act on, so that a
     * screen reader's list of buttons and links can tell them apart. The name is an aria-label made
     * from a message with the item as a parameter (see blog.a11y.* in the bundles), printed with
     * c:out. Buttons, selects and text fields in a c:forEach need one, as do links there whose text is
     * one fixed message.
     */
    @Test
    void testRepeatedControlsSayWhatTheyActOn() throws IOException {
        List<String> unnamed = new ArrayList<>();
        for (Path file : views()) {
            String view = expanded(file);
            Matcher repeated = FOR_EACH.matcher(view);
            while (repeated.find()) {
                for (String control : unnamedControls(simplified(repeated.group(1)))) {
                    unnamed.add(file.getFileName() + ": " + control);
                }
            }
            // the post page's Edit and Delete links: one per page, but read out of context they are just as vague
            for (String control : unnamedControls(simplified(view))) {
                if (control.contains("URL:editPost") || control.contains("URL:deletePost")) {
                    unnamed.add(file.getFileName() + ": " + control);
                }
            }
        }
        assertEquals(new ArrayList<String>(), unnamed, "give these an aria-label that names their item (blog.a11y.*)");
    }

    @Test
    void testTheRepeatedControlCheckFindsUnnamedControls() {
        String unnamed = simplified("<form><input type=\"text\" name=\"title\" value=\"<c:out value='${tag.title}' />\">"
                + "<button type=\"submit\"><fmt:message key='blog.delete' /></button></form>"
                + "<a href=\"<c:url value=''><c:param name='action' value='editPost' /></c:url>\"><fmt:message key=\"blog.edit\" /></a>");
        assertEquals(3, unnamedControls(unnamed).size());
        String named = simplified("<button type=\"submit\" aria-label=\"<c:out value='${deleteLabel}' />\">"
                + "<fmt:message key='blog.delete' /></button>"
                + "<a href=\"x\" class=\"user-login-link\"><c:out value=\"${post.userLogin}\" /></a>");
        assertEquals(new ArrayList<String>(), unnamedControls(named));
    }

    /** An aria-label with a value from the model must print it through c:out, which escapes it */
    @Test
    void testAriaLabelsWithValuesAreEscaped() throws IOException {
        List<String> unescaped = new ArrayList<>();
        for (Path file : views()) {
            Matcher label = ARIA_LABEL.matcher(expanded(file));
            while (label.find()) {
                String value = label.group(1);
                if (value.contains("${") && !ESCAPED_VARIABLE.matcher(value).matches()) {
                    unescaped.add(file.getFileName() + ": " + label.group());
                }
            }
        }
        assertEquals(new ArrayList<String>(), unescaped);
    }

    private static final Pattern META_VALUE = Pattern.compile("\\b(content|href)=\"((?:<[^>]*>|[^\"<])*)\"");

    /**
     * Every page's head describes it (fragment/meta.jspf, from head.jspf, which every page includes):
     * a description, the canonical address and the Open Graph tags, every value from the model
     * printed through c:out, which escapes it
     */
    @Test
    void testEveryHeadHasTheDescriptionCanonicalAddressAndOpenGraphTagsEscaped() throws IOException {
        Path fragments = WEBAPP.resolve(Paths.get("WEB-INF", "fragment"));
        assertTrue(read(fragments.resolve("head.jspf")).contains("<%@ include file=\"/WEB-INF/fragment/meta.jspf\" %>"));
        String meta = JSP_COMMENT.matcher(read(fragments.resolve("meta.jspf"))).replaceAll("");
        for (String tag : new String[] { "<meta name=\"description\"", "<link rel=\"canonical\"",
                "<meta property=\"og:url\"", "<meta property=\"og:type\"", "<meta property=\"og:title\"",
                "<meta property=\"og:description\"", "<meta property=\"og:site_name\"",
                "<meta property=\"og:locale\"", "<meta property=\"article:published_time\"" }) {
            assertTrue(meta.contains(tag), tag);
        }
        List<String> unescaped = new ArrayList<>();
        Matcher value = META_VALUE.matcher(meta);
        while (value.find()) {
            if (!ESCAPED_VARIABLE.matcher(value.group(2)).matches()) {
                unescaped.add(value.group());
            }
        }
        assertEquals(new ArrayList<String>(), unescaped);
    }

    /**
     * The licence of posts and comments (CC BY 4.0, owner's decisions of 2026-12-07) is named in every
     * page's footer, next to the editor's button that publishes and under the text box of both comment
     * forms, as a plain link from the bundles (nothing loaded from another server), which the controls
     * point to with aria-describedby
     */
    @Test
    void testTheFooterTheEditorAndTheCommentFormsNameTheLicence() throws IOException {
        String layout = read(WEBAPP.resolve(Paths.get("WEB-INF", "tags", "template", "base.tag")));
        assertTrue(layout.contains("<fmt:message key=\"blog.licence.url\" var=\"licenceUrl\" />"));
        assertTrue(layout.contains("rel=\"license\""));
        String editor = read(PAGES.resolve("postWrite.jsp"));
        assertTrue(editor.contains("id=\"licence-note\""));
        assertTrue(editor.contains("<select id=\"type\" name=\"type\" aria-describedby=\"licence-note\">"));
        assertTrue(editor.contains("rel=\"license\""));
        // comments are under the same licence (owner, 2026-12-07): both comment forms say so next to
        // the text box, which points to the note
        for (String form : new String[] { "postDetail.jsp", "commentEdit.jsp" }) {
            String view = read(PAGES.resolve(form));
            assertTrue(view.contains("<p id=\"comment-licence\" class=\"form-hint licence-note\"><fmt:message key=\"blog.licence.comment\" />"), form);
            assertTrue(view.contains("aria-describedby=\"${comment_failure ? 'comment-error ' : ''}comment-licence\""), form);
            assertTrue(view.contains("rel=\"license\""), form);
        }
    }

    /** The start tag of a post's title or text on a card or a post page */
    private static final Pattern POST_TITLE_OR_TEXT = Pattern.compile("<(h1|h2|div) class=\"post-(title|content-body)[^\"]*\"[^>]*>");

    /**
     * S9: a post's title and text say the post's language where it is not the page's, on the cards
     * and on the post page, so that screen readers switch voice and browsers hyphenate it rightly
     */
    @Test
    void testPostTitlesAndTextsCarryThePostsLanguage() throws IOException {
        int found = 0;
        for (Path file : new Path[] { WEBAPP.resolve(Paths.get("WEB-INF", "fragment", "post.jspf")), PAGES.resolve("postDetail.jsp") }) {
            Matcher tag = POST_TITLE_OR_TEXT.matcher(read(file));
            while (tag.find()) {
                found++;
                assertTrue(tag.group().contains("${blog:langAttribute(post.language, pageLang)}"), file + ": " + tag.group());
            }
        }
        assertEquals(4, found);
        assertTrue(read(PAGES.resolve("postDetail.jsp")).contains("metaLocale=\"${post.language}\""));
    }

    /** S9: every page that lists posts with their pages offers the language filter above them */
    @Test
    void testEveryPostListOffersTheLanguageFilter() throws IOException {
        List<String> lists = new ArrayList<>();
        for (Path file : views()) {
            String view = read(file);
            if (view.contains("/WEB-INF/fragment/post.jspf\"") && view.contains("/WEB-INF/fragment/pagination.jspf\"")) {
                lists.add(file.getFileName().toString());
                assertTrue(view.contains("<%@ include file=\"/WEB-INF/fragment/languageFilter.jspf\" %>"), file.toString());
            }
        }
        assertTrue(lists.containsAll(Arrays.asList("main.jsp", "search.jsp", "userPost.jsp", "saved.jsp")), lists.toString());
        // trimDirectiveWhitespaces drops a space between two expressions: each attribute brings its own
        String filter = read(WEBAPP.resolve(Paths.get("WEB-INF", "fragment", "languageFilter.jspf")));
        assertFalse(filter.contains("} ${"), "an attribute run into the one before it");
        assertEquals(3, filter.split("aria-current=\\\"page\\\"", -1).length - 1);
    }

    /**
     * Every JSP is compiled with session="false" (the prelude sessionless.jspf), so that an anonymous
     * reader's page opens no session; the views read the session only through base.jspf, whose
     * functions never create one, and the CSRF field, which creates one for a POST form
     */
    @Test
    void testPagesOpenNoSessionOfTheirOwn() throws IOException {
        String webXml = read(WEBAPP.resolve(Paths.get("WEB-INF", "web.xml")));
        assertTrue(webXml.contains("<include-prelude>/WEB-INF/fragment/sessionless.jspf</include-prelude>"));
        assertTrue(read(WEBAPP.resolve(Paths.get("WEB-INF", "fragment", "sessionless.jspf")))
                .contains("<%@ page session=\"false\" %>"));
        List<String> wrong = new ArrayList<>();
        for (Path file : views()) {
            String view = JSP_COMMENT.matcher(read(file)).replaceAll("");
            if (view.contains("sessionScope") || view.contains("pageContext.session")
                    || view.matches("(?s).*session\\s*=\\s*\"true\".*") || view.contains("scope=\"session\"")) {
                wrong.add(file.getFileName().toString());
            }
        }
        assertEquals(new ArrayList<String>(), wrong, "read the session through base.jspf (pageLang, account)");
    }

    private static final Pattern SCRIPT = Pattern.compile("<script\\b((?:<[^>]*>|[^<>])*)>(.*?)</script>", Pattern.DOTALL);
    /** A local script's address: a c:url of a file under /js/ */
    private static final Pattern LOCAL_SCRIPT = Pattern.compile("src=\"<c:url value='/js/([a-zA-Z0-9-]+\\.js)' />\"");
    private static final Pattern EVENT_HANDLER_ATTRIBUTE = Pattern.compile("<[a-zA-Z][^>]*\\son[a-z]+\\s*=", Pattern.CASE_INSENSITIVE);

    /**
     * The scripts the owner allowed (decision 8, updated on 2026-12-07), each with the one view that
     * loads it: js/menu.js closes the menus on every page, js/copy-link.js shows and runs the post's
     * "Copy link" button
     */
    private static final List<String> SCRIPTS = Arrays.asList("head.jspf: menu.js", "postDetail.jsp: copy-link.js");

    /**
     * JavaScript is a small set of optional enhancements, each in a local file: every script element
     * loads one of the listed files under /js/ with defer and has no body, from the view listed for
     * it, every file under /js/ is listed, and no element has an on... attribute (an inline handler),
     * so the pages work as they are without scripts and a Content-Security-Policy without
     * 'unsafe-inline' would fit them
     */
    @Test
    void testScriptsAreListedLocalDeferredAndExternal() throws IOException {
        List<String> wrong = new ArrayList<>();
        List<String> loaded = new ArrayList<>();
        for (Path file : views()) {
            String view = JSP_COMMENT.matcher(read(file)).replaceAll("");
            Matcher script = SCRIPT.matcher(view);
            while (script.find()) {
                String attributes = script.group(1);
                Matcher local = LOCAL_SCRIPT.matcher(attributes);
                if (!local.find() || !attributes.matches("(?s).*\\sdefer[\\s>]?.*")
                        || !script.group(2).trim().isEmpty()) {
                    wrong.add(file.getFileName() + ": " + script.group().replaceAll("\\s+", " "));
                } else {
                    loaded.add(file.getFileName() + ": " + local.group(1));
                }
            }
            if (count(Pattern.compile("<script\\b"), view) != count(SCRIPT, view)) {
                wrong.add(file.getFileName() + ": a <script> without </script>");
            }
            Matcher handler = EVENT_HANDLER_ATTRIBUTE.matcher(view);
            while (handler.find()) {
                wrong.add(file.getFileName() + ": " + handler.group());
            }
        }
        assertEquals(new ArrayList<String>(), wrong);
        Collections.sort(loaded);
        assertEquals(SCRIPTS, loaded, "only the listed scripts, each from its view");
        try (Stream<Path> files = Files.list(WEBAPP.resolve("js"))) {
            assertEquals(Arrays.asList("copy-link.js", "menu.js"),
                    files.map(f -> f.getFileName().toString()).sorted().collect(Collectors.toList()),
                    "every script under /js/ is listed");
        }
    }

    /**
     * The "Copy link" button exists only for the script: hidden in the markup (a reader without
     * JavaScript sees the address to select instead), a plain button outside any form, and its
     * outcome is said in a polite live region (role="status") that the button names
     */
    @Test
    void testTheCopyLinkButtonIsHiddenUntilTheScriptShowsIt() throws IOException {
        String post = read(PAGES.resolve("postDetail.jsp"));
        Matcher button = Pattern.compile("<button type=\"button\" class=\"[^\"]*\\bcopy-link\\b[^\"]*\"((?:<[^>]*>|[^<>])*)>").matcher(post);
        assertTrue(button.find());
        String attributes = button.group(1);
        assertTrue(attributes.matches("(?s)\\s+hidden\\s.*"), attributes);
        assertTrue(attributes.contains("data-url=\"<c:out value='${postAddress}' />\""), attributes);
        assertTrue(attributes.contains("data-status=\"copy-status\""), attributes);
        assertTrue(attributes.contains("data-copied=\"<c:out value='${copiedText}' />\""), attributes);
        assertTrue(attributes.contains("data-failed=\"<c:out value='${copyFailedText}' />\""), attributes);
        assertTrue(post.contains("<span id=\"copy-status\" class=\"copy-status\" role=\"status\"></span>"));
        // the address stays as a link to select
        assertTrue(post.contains("class=\"permalink-url\""));
        String css = read(WEBAPP.resolve(Paths.get("css", "main.css")));
        assertTrue(css.contains(".copy-link[hidden] {\n    display: none;\n}"), "the button class must not show it");
    }

    @Test
    void testTheScriptCheckRefusesInlineAndRemoteScripts() {
        assertTrue(SCRIPT.matcher("<script>alert(1)</script>").find());
        assertFalse(LOCAL_SCRIPT.matcher(" src=\"https://cdn.example/x.js\" defer").find());
        assertTrue(LOCAL_SCRIPT.matcher(" src=\"<c:url value='/js/menu.js' />\" defer").find());
        assertTrue(LOCAL_SCRIPT.matcher(" src=\"<c:url value='/js/copy-link.js' />\" defer").find());
        assertTrue(EVENT_HANDLER_ATTRIBUTE.matcher("<button onclick=\"go()\">").find());
        assertTrue(EVENT_HANDLER_ATTRIBUTE.matcher("<body\n  onLoad='x()'>").find());
        assertFalse(EVENT_HANDLER_ATTRIBUTE.matcher("<a href=\"x\" class=\"one\">").find());
    }

    /** The font, the script and everything else are served by the application: no page calls a third-party server */
    @Test
    void testNothingIsLoadedFromAnotherServer() throws IOException {
        List<String> remote = new ArrayList<>();
        try (Stream<Path> paths = Files.walk(WEBAPP)) {
            for (Path file : paths.filter(p -> p.toString().matches(".*\\.(jsp|jspf|tag|css|js)$")).collect(Collectors.toList())) {
                String text = read(file);
                if (text.contains("fonts.googleapis.com") || text.contains("fonts.gstatic.com")
                        || Pattern.compile("(src|href)=\"https?://|url\\(['\"]?https?://|@import").matcher(text).find()
                        // a script fetches nothing and names no server
                        || (file.toString().endsWith(".js")
                                && Pattern.compile("https?:|//[a-z0-9.-]+\\.[a-z]|fetch\\(|XMLHttpRequest|import\\(|WebSocket")
                                        .matcher(text.replaceAll("(?m)^\\s*//.*$", "")).find())) {
                    remote.add(file.getFileName().toString());
                }
            }
        }
        assertEquals(new ArrayList<String>(), remote);
        assertTrue(Files.isRegularFile(WEBAPP.resolve(Paths.get("fonts", "roboto-slab", "LICENSE.txt"))),
                "the font's licence goes with it");
    }

    /** The actions of the reading pages, which have readable addresses (routing.Routes) */
    private static final Pattern READING_ACTION = Pattern.compile(
            "(?i)(latestPost|postDetail|relatedPost|userProfile|userPost|userComment|archive|tags|about|search|rss|sitemap|robots)");
    /** The value of a c:url: a literal or an EL expression */
    private static final Pattern URL_VALUE = Pattern.compile("<c:url\\b[^>]*?\\bvalue=(['\"])(.*?)\\1");
    /** What a c:url may name: the controller, a file of the application, or a path from the routes helper */
    private static final Pattern ALLOWED_URL_VALUE = Pattern.compile(
            "/controller|/(css|js|fonts)/[a-zA-Z0-9/._-]+|\\$\\{blog:[a-zA-Z]+Path\\([^}]*\\)\\}");
    /** An action named by a c:param, a hidden field or a literal query string */
    private static final Pattern NAMED_ACTION = Pattern.compile(
            "<c:param name='action' value='([^']*)'|name=\"action\" value=\"([^\"]*)\"|[?&]action=([a-zA-Z]+)");

    /**
     * The links of a view to reading pages that do not come from the routes helper: a c:url whose
     * value is neither the controller, a file of the application nor a {@code blog:...Path} function
     * (a relative '' or a hand-written path such as '/' or '/post/...'), and an action of a reading
     * page named by hand with action= (a c:param, a hidden field or a query string)
     */
    static List<String> handBuiltReadingLinks(String view) {
        List<String> found = new ArrayList<>();
        Matcher url = URL_VALUE.matcher(view);
        while (url.find()) {
            if (!ALLOWED_URL_VALUE.matcher(url.group(2)).matches()) {
                found.add("c:url value=" + url.group(2));
            }
        }
        Matcher action = NAMED_ACTION.matcher(view);
        while (action.find()) {
            String name = action.group(1) != null ? action.group(1) : action.group(2) != null ? action.group(2) : action.group(3);
            if (READING_ACTION.matcher(name).matches()) {
                found.add("action=" + name);
            }
        }
        return found;
    }

    /**
     * S13: every link to a reading page (a post, a category, a tag, an author, an archive month, the
     * tag index, the about page, the search, the feed, the home page) is built by the routes helper,
     * {@code <c:url value='${blog:postPath(post.slug)}' />}, so it has the page's readable address and
     * the scheme stays in one place (routing.Routes); forms, the editor, the settings and the admin
     * area keep their /controller addresses
     */
    @Test
    void testLinksToReadingPagesComeFromTheRoutesHelper() throws IOException {
        List<String> found = new ArrayList<>();
        for (Path view : views()) {
            for (String link : handBuiltReadingLinks(JSP_COMMENT.matcher(read(view)).replaceAll(""))) {
                found.add(view.getFileName() + ": " + link);
            }
        }
        assertEquals(new ArrayList<String>(), found);
    }

    @Test
    void testTheReadingLinkCheckFindsHandBuiltLinks() {
        assertEquals(1, handBuiltReadingLinks("<a href=\"<c:url value='/controller'><c:param name='action' value='postDetail' />"
                + "<c:param name='postSlug' value='${post.slug}' /></c:url>\">").size());
        assertEquals(1, handBuiltReadingLinks("<a href=\"<c:url value='' />\">").size());
        assertEquals(1, handBuiltReadingLinks("<a href=\"<c:url value='/' />\">").size());
        assertEquals(1, handBuiltReadingLinks("<a href=\"<c:url value='/post/${post.slug}' />\">").size());
        assertEquals(1, handBuiltReadingLinks("<input type=\"hidden\" name=\"action\" value=\"search\">").size());
        assertEquals(1, handBuiltReadingLinks("<a href=\"controller?action=tags\">").size());
        assertEquals(1, handBuiltReadingLinks("<c:url var=\"u\" value='/controller'><c:param name='action' value='relatedPost' /></c:url>").size());
        assertEquals(0, handBuiltReadingLinks("<a href=\"<c:url value='${blog:postPath(post.slug)}' />\">"
                + "<c:url value='/controller'><c:param name='action' value='settings' /></c:url>"
                + "<c:url value='/css/main.css' /><c:url value='${blog:archivePath(m.year, m.month)}' />").size());
    }
}

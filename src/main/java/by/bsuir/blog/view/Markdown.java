package by.bsuir.blog.view;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;
import org.commonmark.node.AbstractVisitor;
import org.commonmark.node.Block;
import org.commonmark.node.Code;
import org.commonmark.node.FencedCodeBlock;
import org.commonmark.node.HardLineBreak;
import org.commonmark.node.Heading;
import org.commonmark.node.HtmlBlock;
import org.commonmark.node.HtmlInline;
import org.commonmark.node.IndentedCodeBlock;
import org.commonmark.node.Node;
import org.commonmark.node.SoftLineBreak;
import org.commonmark.node.Text;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.NodeRenderer;
import org.commonmark.renderer.html.AttributeProvider;
import org.commonmark.renderer.html.HtmlNodeRendererContext;
import org.commonmark.renderer.html.HtmlRenderer;
import org.commonmark.renderer.html.HtmlWriter;
import org.commonmark.renderer.html.UrlSanitizer;

/**
 * Post bodies are Markdown (CommonMark, without extensions), rendered here for the views: as HTML
 * for the post page (the EL function {@code blog:markdown}) and as plain text for excerpts on cards
 * and in the RSS feed ({@code blog:excerpt}). Comments are not Markdown; they go through
 * {@link TextFormat}.
 * <p>
 * The HTML is safe to print without further escaping, whatever the writer typed:
 * <ul>
 * <li>raw HTML, inline or as a block, is escaped and shown as typed, never interpreted
 * ({@code escapeHtml});</li>
 * <li>every text, attribute and code span is escaped by the renderer;</li>
 * <li>a link may point only to http, https or mailto, or to an address without a scheme (relative
 * to the page); an image only to http, https or a relative address. Any other scheme, such as
 * {@code javascript:}, {@code data:} or {@code vbscript:}, becomes an empty address. The scheme is
 * read after removing the whitespace and control characters that browsers ignore in it.</li>
 * </ul>
 * A single line break inside a paragraph is kept as {@code <br>}, as before Markdown, so the plain
 * text posts written until then read as they did.
 * <p>
 * Headings are one level lower than typed ({@code #} is {@code <h2>}, {@code ######} stays
 * {@code <h6>}): the post's title is the page's only {@code <h1>}. A code block is focusable
 * ({@code <pre tabindex="0">}), so that a keyboard can scroll a long line that the block scrolls.
 */
public final class Markdown {

    private static final Set<String> LINK_SCHEMES = Collections
            .unmodifiableSet(new HashSet<>(Arrays.asList("http", "https", "mailto")));
    private static final Set<String> IMAGE_SCHEMES = Collections
            .unmodifiableSet(new HashSet<>(Arrays.asList("http", "https")));

    /** Both are immutable and thread-safe, so one of each serves every request */
    private static final Parser PARSER = Parser.builder().build();
    private static final HtmlRenderer RENDERER = HtmlRenderer.builder()
            .escapeHtml(true)
            .sanitizeUrls(true)
            .urlSanitizer(new SchemeSanitizer())
            .softbreak("<br>\n")
            .nodeRendererFactory(ShiftedHeading::new)
            .attributeProviderFactory(context -> new FocusableCodeBlock())
            .build();

    private Markdown() {
    }

    /** The Markdown as safe HTML (see the class comment); an empty string for null */
    public static String html(String markdown) {
        if (markdown == null) {
            return "";
        }
        return RENDERER.render(PARSER.parse(markdown));
    }

    /**
     * The text of the Markdown without its markup, for an excerpt: the words of every block, blocks
     * separated by a blank line, line breaks kept, link texts without their addresses, code as
     * typed, raw HTML as typed (it is text here too). Not escaped: print it through
     * {@link TextFormat#paragraphs} or {@code c:out}. An empty string for null.
     */
    public static String text(String markdown) {
        if (markdown == null) {
            return "";
        }
        PlainText text = new PlainText();
        PARSER.parse(markdown).accept(text);
        return text.toString();
    }

    /**
     * The plain {@link #text} cut to at most {@code maxLength} characters, ending with "..." if it
     * was cut
     */
    public static String excerpt(String markdown, int maxLength) {
        return StringUtils.abbreviate(text(markdown), maxLength);
    }

    /** Whether the address may be used in a link (or, if {@code image}, an image) */
    static boolean isSafeUrl(String url, boolean image) {
        String scheme = scheme(url);
        return scheme == null || (image ? IMAGE_SCHEMES : LINK_SCHEMES).contains(scheme);
    }

    /**
     * The lower-case scheme of the address, null if it has none: what comes before the first colon,
     * if no slash, question mark or number sign comes before it. Whitespace and control characters
     * are removed first, as browsers remove them ("java\tscript:" is a javascript: address).
     */
    private static String scheme(String url) {
        StringBuilder cleaned = new StringBuilder(url.length());
        for (int i = 0; i < url.length(); i++) {
            char c = url.charAt(i);
            if (c > ' ' && c != '\u007f') {
                cleaned.append(c);
            }
        }
        for (int i = 0; i < cleaned.length(); i++) {
            char c = cleaned.charAt(i);
            if (c == ':') {
                return cleaned.substring(0, i).toLowerCase(Locale.ROOT);
            }
            if (c == '/' || c == '?' || c == '#') {
                return null;
            }
        }
        return null;
    }

    /** Renders a heading one level lower than typed, at most h6 (see the class comment) */
    private static final class ShiftedHeading implements NodeRenderer {

        private final HtmlNodeRendererContext context;
        private final HtmlWriter html;

        ShiftedHeading(HtmlNodeRendererContext context) {
            this.context = context;
            this.html = context.getWriter();
        }

        @Override
        public Set<Class<? extends Node>> getNodeTypes() {
            return Collections.<Class<? extends Node>>singleton(Heading.class);
        }

        @Override
        public void render(Node node) {
            String tag = "h" + Math.min(((Heading) node).getLevel() + 1, 6);
            this.html.line();
            this.html.tag(tag, this.context.extendAttributes(node, tag, Collections.<String, String>emptyMap()));
            for (Node child = node.getFirstChild(); child != null; child = child.getNext()) {
                this.context.render(child);
            }
            this.html.tag("/" + tag);
            this.html.line();
        }
    }

    /** Makes the {@code <pre>} of a code block focusable (see the class comment) */
    private static final class FocusableCodeBlock implements AttributeProvider {

        @Override
        public void setAttributes(Node node, String tagName, Map<String, String> attributes) {
            if ("pre".equals(tagName) && (node instanceof FencedCodeBlock || node instanceof IndentedCodeBlock)) {
                attributes.put("tabindex", "0");
            }
        }
    }

    /** Refuses the addresses {@link #isSafeUrl} refuses; the renderer then writes an empty one */
    private static final class SchemeSanitizer
            implements UrlSanitizer {

        @Override
        public String sanitizeLinkUrl(String url) {
            return isSafeUrl(url, false) ? url : "";
        }

        @Override
        public String sanitizeImageUrl(String url) {
            return isSafeUrl(url, true) ? url : "";
        }
    }

    /** Collects the text of a document, a blank line between blocks */
    private static final class PlainText
            extends AbstractVisitor {

        private final StringBuilder text = new StringBuilder();

        @Override
        public void visit(Text node) {
            this.text.append(node.getLiteral());
        }

        @Override
        public void visit(Code node) {
            this.text.append(node.getLiteral());
        }

        @Override
        public void visit(HtmlInline node) {
            this.text.append(node.getLiteral());
        }

        @Override
        public void visit(SoftLineBreak node) {
            this.text.append('\n');
        }

        @Override
        public void visit(HardLineBreak node) {
            this.text.append('\n');
        }

        @Override
        public void visit(FencedCodeBlock node) {
            block(node.getLiteral());
        }

        @Override
        public void visit(IndentedCodeBlock node) {
            block(node.getLiteral());
        }

        @Override
        public void visit(HtmlBlock node) {
            block(node.getLiteral());
        }

        @Override
        protected void visitChildren(Node parent) {
            for (Node node = parent.getFirstChild(); node != null; node = node.getNext()) {
                // a leaf block (paragraph, heading) starts after a blank line; containers (lists,
                // quotes) only hold blocks
                if (node instanceof Block && node.getFirstChild() != null && !(node.getFirstChild() instanceof Block)) {
                    separate();
                }
                node.accept(this);
            }
        }

        private void block(String literal) {
            separate();
            this.text.append(literal.replaceAll("\\s+$", ""));
        }

        private void separate() {
            if (this.text.length() > 0) {
                this.text.append("\n\n");
            }
        }

        @Override
        public String toString() {
            return this.text.toString().trim();
        }
    }
}

package by.bsuir.blog.service.util;

import org.commonmark.node.AbstractVisitor;
import org.commonmark.node.Code;
import org.commonmark.node.FencedCodeBlock;
import org.commonmark.node.HtmlBlock;
import org.commonmark.node.HtmlInline;
import org.commonmark.node.IndentedCodeBlock;
import org.commonmark.node.Text;
import org.commonmark.parser.Parser;

/**
 * How long a post takes to read: "N min read" on its card and its page.
 * <p>
 * The words are counted in the post's text without its Markdown markup, the same text an excerpt
 * shows ({@code view.Markdown.text}): the words of paragraphs, headings, list items and quotes, of
 * code spans and code blocks and of raw HTML (which the page shows as typed), but not link addresses
 * or the markup characters themselves. A word is a run of characters between whitespace that holds at
 * least one letter or digit, so a dash or a list bullet standing alone is not one.
 * <p>
 * The count is stored with the post ({@code p_wordCount}, written by {@code PostService.save} and
 * {@code update}), because list pages read only the first 2000 characters of a body: counting there
 * would cut long posts short, and counting in SQL could not tell markup from words.
 * <p>
 * {@link #WORDS_PER_MINUTE} is one figure for both languages: a meta-analysis of 190 studies
 * (Brysbaert, 2019, Journal of Memory and Language 109) puts adults' silent reading of English
 * non-fiction at 238 words a minute, and the standardised texts of Trauzettel-Klosinski et al. (2012,
 * IReST) at 228 for English and 184 for Russian, whose words are longer. 200 lies between the two
 * languages and allows for the technical texts of this blog, which are read more slowly than the
 * prose those figures come from.
 */
public final class ReadingTime {

    /** The reading speed the estimate assumes, in words a minute (see the class comment) */
    public static final int WORDS_PER_MINUTE = 200;

    /** Thread-safe, so one parses every post */
    private static final Parser PARSER = Parser.builder().build();

    private ReadingTime() {
    }

    /** The number of words of the Markdown's text (see the class comment); 0 for null or no text */
    public static int words(String markdown) {
        if (markdown == null) {
            return 0;
        }
        WordCounter counter = new WordCounter();
        PARSER.parse(markdown).accept(counter);
        return counter.words;
    }

    /** The number of words in plain text: runs between whitespace with at least one letter or digit */
    static int wordsOfText(String text) {
        int words = 0;
        // whether the current run between whitespace has been counted already
        boolean counted = false;
        for (int i = 0; i < text.length();) {
            int c = text.codePointAt(i);
            i += Character.charCount(c);
            if (Character.isWhitespace(c) || Character.isSpaceChar(c)) {
                counted = false;
            } else {
                if (!counted && Character.isLetterOrDigit(c)) {
                    words++;
                    counted = true;
                }
            }
        }
        return words;
    }

    /**
     * The minutes a text of this many words takes at {@link #WORDS_PER_MINUTE}, rounded up and at
     * least 1 (a post of a few words still takes a moment, and "0 min read" says nothing)
     */
    public static int minutes(int words) {
        return Math.max(1, (words + WORDS_PER_MINUTE - 1) / WORDS_PER_MINUTE);
    }

    /**
     * Counts the words of the nodes whose text a reader reads. Each literal is counted on its own: two
     * text nodes are always separated in the rendered text by markup that is no letter (emphasis,
     * a link) or by a block break, except where markup splits a word ("un*usual*"), which is then
     * counted twice; rare enough not to matter for an estimate.
     */
    private static final class WordCounter
            extends AbstractVisitor {

        int words;

        @Override
        public void visit(Text node) {
            this.words += wordsOfText(node.getLiteral());
        }

        @Override
        public void visit(Code node) {
            this.words += wordsOfText(node.getLiteral());
        }

        @Override
        public void visit(HtmlInline node) {
            this.words += wordsOfText(node.getLiteral());
        }

        @Override
        public void visit(FencedCodeBlock node) {
            this.words += wordsOfText(node.getLiteral());
        }

        @Override
        public void visit(IndentedCodeBlock node) {
            this.words += wordsOfText(node.getLiteral());
        }

        @Override
        public void visit(HtmlBlock node) {
            this.words += wordsOfText(node.getLiteral());
        }
    }
}

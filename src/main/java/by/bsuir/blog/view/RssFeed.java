package by.bsuir.blog.view;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.List;

import by.bsuir.blog.dto.Post;

/**
 * The RSS 2.0 document of a list of posts. Every text is escaped for XML, and characters that XML
 * 1.0 does not allow (most control characters) are left out, so the document is well-formed
 * whatever the posts contain. Dates are RFC 822 dates in UTC ({@code Wed, 1 Jan 2030 09:00:00 GMT}),
 * the form RSS 2.0 requires; descriptions are plain-text excerpts of the Markdown, never HTML.
 */
public final class RssFeed {

    /** How long a post's description is at most */
    static final int EXCERPT_LENGTH = 400;

    /** RFC 1123, the four-digit-year profile of RFC 822 that RSS 2.0 asks for, always in UTC */
    private static final DateTimeFormatter RFC_822 = DateTimeFormatter.RFC_1123_DATE_TIME.withZone(ZoneOffset.UTC);

    private RssFeed() {
    }

    /**
     * @param base
     *            the application's absolute address without a trailing slash ({@link SiteUrl#base})
     * @param title
     *            the channel's title
     * @param description
     *            the channel's description
     * @param language
     *            the channel's language, e.g. {@code en}
     * @param copyright
     *            the channel's copyright notice: the posts' licence
     * @param posts
     *            the posts, newest first; each needs a title, slug, content and publication date
     */
    public static String of(String base, String title, String description, String language, String copyright,
            List<Post> posts) {
        StringBuilder xml = new StringBuilder(2048);
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        xml.append("<rss version=\"2.0\" xmlns:atom=\"http://www.w3.org/2005/Atom\">\n");
        xml.append("<channel>\n");
        element(xml, "title", title);
        element(xml, "link", base + "/controller");
        element(xml, "description", description);
        element(xml, "language", language);
        element(xml, "copyright", copyright);
        xml.append("<atom:link href=\"").append(escape(base + "/controller?action=rss"))
                .append("\" rel=\"self\" type=\"application/rss+xml\"/>\n");
        if (!posts.isEmpty() && posts.get(0).getPublishedAt() != null) {
            element(xml, "lastBuildDate", date(posts.get(0).getPublishedAt()));
        }
        for (Post post : posts) {
            String link = postUrl(base, post.getSlug());
            xml.append("<item>\n");
            element(xml, "title", post.getTitle());
            element(xml, "link", link);
            xml.append("<guid isPermaLink=\"true\">").append(escape(link)).append("</guid>\n");
            if (post.getPublishedAt() != null) {
                element(xml, "pubDate", date(post.getPublishedAt()));
            }
            // the English title, whatever the channel's language: feed readers fetch without a session
            if (post.getCategory() != null && post.getCategory().getTitleEn() != null) {
                element(xml, "category", post.getCategory().getTitleEn());
            }
            element(xml, "description", Markdown.excerpt(post.getContent(), EXCERPT_LENGTH));
            xml.append("</item>\n");
        }
        xml.append("</channel>\n");
        xml.append("</rss>\n");
        return xml.toString();
    }

    /** The absolute address of a post's page */
    static String postUrl(String base, String slug) {
        try {
            return base + "/controller?action=postDetail&postSlug=" + URLEncoder.encode(slug, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException("UTF-8 is always supported", e);
        }
    }

    /** The date as RFC 822 wants it, in UTC */
    static String date(Date date) {
        return RFC_822.format(date.toInstant());
    }

    private static void element(StringBuilder xml, String name, String text) {
        xml.append('<').append(name).append('>').append(escape(text == null ? "" : text)).append("</")
                .append(name).append(">\n");
    }

    /**
     * The text with {@code & < > " '} as character references and without the characters XML 1.0
     * forbids: controls other than tab, line feed and carriage return, U+FFFE, U+FFFF and unpaired
     * surrogates
     */
    static String escape(String text) {
        StringBuilder escaped = new StringBuilder(text.length() + 16);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
            case '&':
                escaped.append("&amp;");
                break;
            case '<':
                escaped.append("&lt;");
                break;
            case '>':
                escaped.append("&gt;");
                break;
            case '"':
                escaped.append("&quot;");
                break;
            case '\'':
                escaped.append("&apos;");
                break;
            default:
                if (Character.isHighSurrogate(c) && i + 1 < text.length() && Character.isLowSurrogate(text.charAt(i + 1))) {
                    escaped.append(c).append(text.charAt(++i));
                } else if (isAllowed(c)) {
                    escaped.append(c);
                }
            }
        }
        return escaped.toString();
    }

    private static boolean isAllowed(char c) {
        return c == '\t' || c == '\n' || c == '\r' || (c >= 0x20 && c <= 0xD7FF) || (c >= 0xE000 && c <= 0xFFFD);
    }
}

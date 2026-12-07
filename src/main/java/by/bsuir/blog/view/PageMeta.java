package by.bsuir.blog.view;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.temporal.ChronoUnit;
import java.util.Date;

import jakarta.servlet.http.HttpServletRequest;

import org.apache.commons.lang3.StringUtils;

/**
 * The values of the tags that describe a page to search engines and to the previews that messengers
 * and social networks show for a shared link ({@code fragment/meta.jspf}, in every {@code <head>}):
 * the description, the canonical address and the Open Graph tags. The views call these functions as
 * {@code blog:metaDescription}, {@code blog:canonicalUrl}, {@code blog:absoluteUrl},
 * {@code blog:postPath}, {@code blog:isoTime} and {@code blog:ogLocale}; the values are not escaped,
 * so the views print them through {@code c:out}.
 * <p>
 * Every address is absolute and built from the request ({@link SiteUrl}), never configured.
 */
public final class PageMeta {

    /**
     * The longest description, in characters: search engines show about 150 to 160, and messengers a
     * little more, so a longer text would only be cut by them
     */
    public static final int DESCRIPTION_LENGTH = 200;

    private PageMeta() {
    }

    /**
     * A post's description: the plain text of its Markdown ({@link Markdown#text}) on one line, its
     * runs of whitespace (line breaks too) made one space, cut to {@link #DESCRIPTION_LENGTH}
     * characters with "..." at the end if it was cut; an empty string for a post without text, for
     * which the page uses the blog's description.
     */
    public static String description(String markdown) {
        String text = Markdown.text(markdown).replaceAll("\\s+", " ").trim();
        return StringUtils.abbreviate(text, DESCRIPTION_LENGTH);
    }

    /**
     * The absolute address of the page being shown, as the browser asked for it (scheme, host, port,
     * context path, path and query, {@link ViewSession#currentPage}); null for a page that was not
     * asked for by GET or is an error page, which has no address of its own to give.
     */
    public static String canonical(HttpServletRequest request) {
        String page = ViewSession.currentPage(request);
        return page == null ? null : SiteUrl.origin(request) + page;
    }

    /**
     * The absolute address of a path inside the application ({@code /controller?action=about}): the
     * request's scheme, host, port and context path in front of it
     */
    public static String absolute(HttpServletRequest request, String pathInsideApp) {
        return SiteUrl.base(request) + pathInsideApp;
    }

    /**
     * The path inside the application of the post with this slug, the one address of the post that its
     * canonical link, its Open Graph tags and its share links give, whatever else the address it was
     * opened with carried
     */
    public static String postPath(String slug) {
        return "/controller?action=postDetail&postSlug=" + URLEncoder.encode(slug, StandardCharsets.UTF_8);
    }

    /**
     * The moment in ISO 8601 in UTC, to the second, as Open Graph's dates are written
     * ({@code 2021-12-29T19:11:00Z}); an empty string for null
     */
    public static String isoTime(Date time) {
        return time == null ? "" : time.toInstant().truncatedTo(ChronoUnit.SECONDS).toString();
    }

    /** The Open Graph locale of the page's language: {@code ru_RU} for {@code ru}, else {@code en_US} */
    public static String ogLocale(String language) {
        return "ru".equals(language) ? "ru_RU" : "en_US";
    }
}

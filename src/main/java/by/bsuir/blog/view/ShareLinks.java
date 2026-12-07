package by.bsuir.blog.view;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The share links under a post (the EL function {@code blog:shareLinks}): plain links to the share
 * pages of Telegram, X and VK and a {@code mailto:} address, each with the post's absolute address and
 * title in its query. They are ordinary links: the page loads nothing from those services (no button
 * images, no scripts, no counters), so a reader's visit tells them nothing until the reader follows a
 * link. Values are encoded with UTF-8 and every space as {@code %20}, which both the web services and
 * mail programs read ({@code +} means a space in a web form's query, but not in a {@code mailto:}
 * address, RFC 6068).
 */
public final class ShareLinks {

    /** A link to share a page: the message key of the service's name, and the address */
    public static final class Link {

        private final String nameKey;
        private final String url;

        Link(String nameKey, String url) {
            this.nameKey = nameKey;
            this.url = url;
        }

        /** The message key of the service's name, e.g. {@code blog.share.telegram} */
        public String getNameKey() {
            return nameKey;
        }

        /** The address of the share link; not escaped for HTML, print it with c:out */
        public String getUrl() {
            return url;
        }
    }

    private ShareLinks() {
    }

    /** The share links of the page at {@code pageUrl} (absolute) with this title, in the order shown */
    public static List<Link> of(String pageUrl, String title) {
        String url = encode(pageUrl);
        String text = encode(title);
        return Collections.unmodifiableList(Arrays.asList(
                new Link("blog.share.telegram", "https://t.me/share/url?url=" + url + "&text=" + text),
                new Link("blog.share.x", "https://x.com/intent/tweet?url=" + url + "&text=" + text),
                new Link("blog.share.vk", "https://vk.com/share.php?url=" + url + "&title=" + text),
                new Link("blog.share.email", "mailto:?subject=" + text + "&body=" + url)));
    }

    /** The text percent-encoded as UTF-8, a space as %20 (a {@code +} of the text becomes %2B) */
    static String encode(String text) {
        return URLEncoder.encode(text == null ? "" : text, StandardCharsets.UTF_8).replace("+", "%20");
    }
}

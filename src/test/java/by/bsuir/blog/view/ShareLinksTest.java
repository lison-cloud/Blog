package by.bsuir.blog.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

class ShareLinksTest {

    private static final String POST = "http://localhost:8080/blog/controller?action=postDetail&postSlug=pools";
    private static final String ENCODED_POST = "http%3A%2F%2Flocalhost%3A8080%2Fblog%2Fcontroller%3Faction%3DpostDetail%26postSlug%3Dpools";

    private static String url(List<ShareLinks.Link> links, String key) {
        return links.stream().filter(link -> link.getNameKey().equals(key)).findFirst().get().getUrl();
    }

    @Test
    void testOffersTelegramXVkAndEmailInThatOrder() {
        assertEquals(List.of("blog.share.telegram", "blog.share.x", "blog.share.vk", "blog.share.email"),
                ShareLinks.of(POST, "Pools").stream().map(ShareLinks.Link::getNameKey).collect(Collectors.toList()));
    }

    @Test
    void testEachLinkCarriesTheEncodedAddressAndTitle() {
        List<ShareLinks.Link> links = ShareLinks.of(POST, "Pools & queues");
        assertEquals("https://t.me/share/url?url=" + ENCODED_POST + "&text=Pools%20%26%20queues",
                url(links, "blog.share.telegram"));
        assertEquals("https://x.com/intent/tweet?url=" + ENCODED_POST + "&text=Pools%20%26%20queues",
                url(links, "blog.share.x"));
        assertEquals("https://vk.com/share.php?url=" + ENCODED_POST + "&title=Pools%20%26%20queues",
                url(links, "blog.share.vk"));
        assertEquals("mailto:?subject=Pools%20%26%20queues&body=" + ENCODED_POST, url(links, "blog.share.email"));
    }

    /** A title cannot add a parameter, end the address or break out of the attribute */
    @Test
    void testATitleCannotChangeTheLinksStructure() {
        for (ShareLinks.Link link : ShareLinks.of(POST, "a&text=evil#x \"><script>+")) {
            String query = link.getUrl().substring(link.getUrl().indexOf('?') + 1);
            assertEquals(2, query.split("&").length, link.getUrl());
            assertFalse(link.getUrl().contains("\""), link.getUrl());
            assertFalse(link.getUrl().contains("<"), link.getUrl());
            assertFalse(link.getUrl().contains("#"), link.getUrl());
            assertFalse(link.getUrl().contains(" "), link.getUrl());
            assertTrue(link.getUrl().contains("%2B"), "a plus of the title stays a plus: " + link.getUrl());
        }
    }

    @Test
    void testCyrillicIsEncodedAsUtf8() {
        assertEquals("%D0%94%D0%B8%D0%B7%D0%B0%D0%B9%D0%BD", ShareLinks.encode("Дизайн"));
        assertEquals("", ShareLinks.encode(null));
    }
}

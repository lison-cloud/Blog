package by.bsuir.blog.view;

import java.sql.Timestamp;
import java.time.temporal.ChronoUnit;

import by.bsuir.blog.dto.CategoryCount;
import by.bsuir.blog.dto.MonthCount;
import by.bsuir.blog.dto.Sitemap;
import by.bsuir.blog.dto.SitemapPost;
import by.bsuir.blog.dto.TagCount;
import by.bsuir.blog.routing.Routes;

/**
 * The sitemap (sitemaps.org protocol 0.9) of the reading pages: the home page, the tag index and the
 * about page, then every category, tag and archive month with visible posts, then the visible posts,
 * each by its absolute readable address ({@link Routes}). A post's {@code lastmod} is the later of
 * its publication and its last update, the home page's that of the most recently changed post, in
 * the W3C Datetime format in UTC ({@code 2022-01-01T11:43:00Z}). Every address is escaped for XML,
 * and at most {@link #MAX_URLS} are listed, the protocol's limit for one file.
 */
public final class SitemapXml {

    /** The most addresses one sitemap file may hold */
    static final int MAX_URLS = 50000;

    private SitemapXml() {
    }

    /**
     * @param base
     *            the application's absolute address without a trailing slash ({@link SiteUrl#base})
     */
    public static String of(String base, Sitemap sitemap) {
        Urls urls = new Urls(base);
        urls.add(Routes.home(), sitemap.getPosts().isEmpty() ? null : sitemap.getPosts().get(0).getLastModified());
        urls.add(Routes.tagIndex(), null);
        urls.add(Routes.about(), null);
        for (CategoryCount category : sitemap.getCategories()) {
            urls.add(Routes.category(category.getSlug()), null);
        }
        for (TagCount tag : sitemap.getTags()) {
            urls.add(Routes.tag(tag.getTitle()), null);
        }
        for (MonthCount month : sitemap.getMonths()) {
            urls.add(Routes.archive(month.getYear(), month.getMonth()), null);
        }
        for (SitemapPost post : sitemap.getPosts()) {
            urls.add(Routes.post(post.getSlug()), post.getLastModified());
        }
        return urls.end();
    }

    /** The W3C Datetime of a moment, to the second, in UTC */
    static String w3cDate(Timestamp time) {
        return time.toInstant().truncatedTo(ChronoUnit.SECONDS).toString();
    }

    /** The document being written and the number of addresses in it */
    private static final class Urls {

        private final String base;
        private final StringBuilder xml = new StringBuilder(8192);
        private int count;

        Urls(String base) {
            this.base = base;
            this.xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
            this.xml.append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");
        }

        void add(String path, Timestamp lastModified) {
            if (this.count == MAX_URLS) {
                return;
            }
            this.count++;
            this.xml.append("<url><loc>").append(RssFeed.escape(this.base + path)).append("</loc>");
            if (lastModified != null) {
                this.xml.append("<lastmod>").append(w3cDate(lastModified)).append("</lastmod>");
            }
            this.xml.append("</url>\n");
        }

        String end() {
            return this.xml.append("</urlset>\n").toString();
        }
    }
}

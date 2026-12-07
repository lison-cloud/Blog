package by.bsuir.blog.dto;

import java.io.Serializable;
import java.sql.Timestamp;

/**
 * A post as the sitemap lists it: its slug and when it last changed, the later of its publication
 * and its last update ({@code p_slug} and the computed column {@code p_lastModified}, UTC)
 */
public class SitemapPost
        implements Serializable {

    private static final long serialVersionUID = 1L;

    private String slug;
    private Timestamp lastModified;

    public SitemapPost() {
    }

    public SitemapPost(String slug, Timestamp lastModified) {
        this.slug = slug;
        this.lastModified = lastModified;
    }

    public String getSlug() {
        return slug;
    }

    public void setSlug(String slug) {
        this.slug = slug;
    }

    public Timestamp getLastModified() {
        return lastModified;
    }

    public void setLastModified(Timestamp lastModified) {
        this.lastModified = lastModified;
    }

    @Override
    public String toString() {
        return "SitemapPost [slug=" + slug + ", lastModified=" + lastModified + "]";
    }
}

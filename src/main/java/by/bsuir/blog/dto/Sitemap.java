package by.bsuir.blog.dto;

import java.io.Serializable;
import java.util.Collections;
import java.util.List;

/**
 * What the sitemap lists besides its fixed pages, all of it visible to the public now: the posts
 * with their last change, the categories and tags that have such posts, and the months with posts.
 * Immutable.
 */
public final class Sitemap
        implements Serializable {

    private static final long serialVersionUID = 1L;

    private final List<SitemapPost> posts;
    private final List<CategoryCount> categories;
    private final List<TagCount> tags;
    private final List<MonthCount> months;

    public Sitemap(List<SitemapPost> posts, List<CategoryCount> categories, List<TagCount> tags,
            List<MonthCount> months) {
        this.posts = Collections.unmodifiableList(posts);
        this.categories = Collections.unmodifiableList(categories);
        this.tags = Collections.unmodifiableList(tags);
        this.months = Collections.unmodifiableList(months);
    }

    /** The most recently changed first */
    public List<SitemapPost> getPosts() {
        return posts;
    }

    public List<CategoryCount> getCategories() {
        return categories;
    }

    public List<TagCount> getTags() {
        return tags;
    }

    /** The newest first */
    public List<MonthCount> getMonths() {
        return months;
    }
}

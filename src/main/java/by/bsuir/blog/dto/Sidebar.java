package by.bsuir.blog.dto;

import java.io.Serializable;
import java.util.Collections;
import java.util.List;

/**
 * What the sidebar beside the reading pages shows, each with the number of posts the public sees:
 * the categories that have such posts, the most used tags and the months with posts. Immutable.
 */
public final class Sidebar
        implements Serializable {

    private static final long serialVersionUID = 1L;

    private final List<CategoryCount> categories;
    private final List<TagCount> tags;
    private final List<MonthCount> months;

    public Sidebar(List<CategoryCount> categories, List<TagCount> tags, List<MonthCount> months) {
        this.categories = Collections.unmodifiableList(categories);
        this.tags = Collections.unmodifiableList(tags);
        this.months = Collections.unmodifiableList(months);
    }

    /** In the order they were created, as the navbar lists them */
    public List<CategoryCount> getCategories() {
        return categories;
    }

    /** The most used first, then by title */
    public List<TagCount> getTags() {
        return tags;
    }

    /** The newest first */
    public List<MonthCount> getMonths() {
        return months;
    }
}

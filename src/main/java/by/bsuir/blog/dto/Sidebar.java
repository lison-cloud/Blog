package by.bsuir.blog.dto;

import java.io.Serializable;
import java.util.Collections;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
    private final List<ArchiveYear> years;

    public Sidebar(List<CategoryCount> categories, List<TagCount> tags, List<MonthCount> months) {
        this.categories = Collections.unmodifiableList(categories);
        this.tags = Collections.unmodifiableList(tags);
        this.months = Collections.unmodifiableList(months);
        this.years = Collections.unmodifiableList(byYear(months));
    }

    /**
     * The months grouped by year, in their order: the newest first, as the repository gives them;
     * a year's months stay together even if the list were not sorted
     */
    static List<ArchiveYear> byYear(List<MonthCount> months) {
        Map<Integer, List<MonthCount>> years = new LinkedHashMap<>();
        for (MonthCount month : months) {
            years.computeIfAbsent(month.getYear(), year -> new ArrayList<>()).add(month);
        }
        List<ArchiveYear> grouped = new ArrayList<>();
        years.forEach((year, ofYear) -> grouped.add(new ArchiveYear(year, ofYear)));
        return grouped;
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

    /** The months grouped by year, the newest year first, as the archive shows them */
    public List<ArchiveYear> getYears() {
        return years;
    }
}

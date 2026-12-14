package by.bsuir.blog.dto;

import java.io.Serializable;
import java.util.Collections;
import java.util.List;

/**
 * A year of the sidebar's archive: its months with posts, newest first, and the number of posts of
 * all of them. The sidebar shows each year as a disclosure ({@code <details>}) holding its months, so
 * that the list does not grow without end. Immutable.
 */
public final class ArchiveYear
        implements Serializable {

    private static final long serialVersionUID = 1L;

    private final int year;
    private final List<MonthCount> months;
    private final long posts;

    public ArchiveYear(int year, List<MonthCount> months) {
        this.year = year;
        this.months = Collections.unmodifiableList(months);
        this.posts = months.stream().mapToLong(MonthCount::getPosts).sum();
    }

    public int getYear() {
        return year;
    }

    /** The year's months with posts, newest first */
    public List<MonthCount> getMonths() {
        return months;
    }

    /** The posts of all its months */
    public long getPosts() {
        return posts;
    }
}

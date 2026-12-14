package by.bsuir.blog.dto;

import java.io.Serializable;

/**
 * A month (in UTC) with the number of posts published in it that the public sees, as the sidebar's
 * archive lists it: the computed columns {@code p_year}, {@code p_month} (1 to 12) and {@code posts}
 */
public class MonthCount
        implements Serializable {

    private static final long serialVersionUID = 1L;

    private int year;
    private int month;
    private long posts;

    public MonthCount() {
    }

    public int getYear() {
        return year;
    }

    public void setYear(int year) {
        this.year = year;
    }

    public int getMonth() {
        return month;
    }

    public void setMonth(int month) {
        this.month = month;
    }

    public long getPosts() {
        return posts;
    }

    public void setPosts(long posts) {
        this.posts = posts;
    }

    @Override
    public String toString() {
        return "MonthCount [year=" + year + ", month=" + month + ", posts=" + posts + "]";
    }
}

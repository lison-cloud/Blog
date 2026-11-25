package by.bsuir.blog.dto;

import java.io.Serializable;
import java.util.Collections;
import java.util.List;

/**
 * One page of a list that is shown {@link #SIZE} items at a time, newest first: page 1 holds the
 * newest items, and "older" leads to higher numbers. Immutable.
 */
public final class Page<T>
        implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * Items per page of every post list (feed, category, tag, a user's posts, search results). A
     * constant, not a setting: it is a decision about how the pages look, the same for every
     * deployment, and ten excerpts make a page of reasonable length.
     */
    public static final int SIZE = 10;

    private final List<T> items;
    private final int number;
    private final long total;

    /**
     * @param items
     *            the items of this page, at most {@link #SIZE}
     * @param number
     *            the page's number, from 1
     * @param total
     *            how many items the whole list has
     */
    public Page(List<T> items, int number, long total) {
        this.items = Collections.unmodifiableList(items);
        this.number = number;
        this.total = total;
    }

    /** How many pages a list of {@code total} items fills; 1 for an empty list, which shows one empty page */
    public static int count(long total) {
        return (int) Math.max(1, (total + SIZE - 1) / SIZE);
    }

    /** Whether page {@code number} exists in a list of {@code total} items (page 1 always does) */
    public static boolean exists(int number, long total) {
        return number >= 1 && number <= count(total);
    }

    /** How many items come before page {@code number} (from 1) */
    public static long offset(int number) {
        return (long) (number - 1) * SIZE;
    }

    public List<T> getItems() {
        return items;
    }

    public int getNumber() {
        return number;
    }

    public long getTotal() {
        return total;
    }

    /** The number of the last page */
    public int getCount() {
        return count(this.total);
    }

    /** Whether there is a page of newer items, the one before this */
    public boolean isNewer() {
        return this.number > 1;
    }

    /** Whether there is a page of older items, the one after this */
    public boolean isOlder() {
        return this.number < getCount();
    }
}

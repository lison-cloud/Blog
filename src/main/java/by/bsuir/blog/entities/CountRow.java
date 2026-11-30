package by.bsuir.blog.entities;

import java.io.Serializable;

/** The result of a {@code SELECT COUNT(*) AS total ...} query */
public class CountRow
        implements Serializable {

    private static final long serialVersionUID = 1L;

    private long total;

    public CountRow() {
    }

    public long getTotal() {
        return total;
    }

    public void setTotal(long total) {
        this.total = total;
    }
}

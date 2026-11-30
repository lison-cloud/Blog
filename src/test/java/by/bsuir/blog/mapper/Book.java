package by.bsuir.blog.mapper;

/**
 * Test-only persisted class for the mapper tests. It belongs to no blog table,
 * so the tests do not depend on the application's metadata.
 */
public class Book {

    private long id;
    private String title;
    private Integer pages;

    public Book() {
    }

    public Book(long id, String title, Integer pages) {
        this.id = id;
        this.title = title;
        this.pages = pages;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public Integer getPages() {
        return pages;
    }

    public void setPages(Integer pages) {
        this.pages = pages;
    }
}

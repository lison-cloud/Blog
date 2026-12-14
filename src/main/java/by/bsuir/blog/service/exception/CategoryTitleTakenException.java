package by.bsuir.blog.service.exception;

/**
 * Another category already has this English or Russian title ({@code c_title_en} and
 * {@code c_title_ru} are each unique, without case); {@link #getTitle()} is the title that is taken,
 * for the admin's message.
 */
public class CategoryTitleTakenException
        extends TitleTakenException {

    private static final long serialVersionUID = 1L;

    private final String title;

    public CategoryTitleTakenException(String title) {
        super("category title is taken");
        this.title = title;
    }

    public CategoryTitleTakenException(String title, Throwable cause) {
        super("category title is taken", cause);
        this.title = title;
    }

    /** The title another category has */
    public String getTitle() {
        return this.title;
    }

}

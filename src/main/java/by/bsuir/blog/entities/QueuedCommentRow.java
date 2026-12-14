package by.bsuir.blog.entities;

/**
 * A comment of the admin's moderation queue: the comment with its author's login, as
 * {@link PostCommentRow}, plus the title and slug of its post ({@code p_title}, {@code p_slug}),
 * read in one join of {@code post_comment}, {@code user} and {@code post}
 */
public class QueuedCommentRow
        extends PostCommentRow {

    private static final long serialVersionUID = 1L;

    private String postTitle;
    private String postSlug;

    public QueuedCommentRow() {
    }

    public String getPostTitle() {
        return postTitle;
    }

    public void setPostTitle(String postTitle) {
        this.postTitle = postTitle;
    }

    public String getPostSlug() {
        return postSlug;
    }

    public void setPostSlug(String postSlug) {
        this.postSlug = postSlug;
    }
}

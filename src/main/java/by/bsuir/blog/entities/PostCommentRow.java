package by.bsuir.blog.entities;

/**
 * A comment as it is shown: the columns of {@code post_comment} plus its author's {@code u_login},
 * read in one join with {@code user}. The comment refers to its author by id (review G3), so a
 * changed login shows on every comment at once and nothing has to rename them.
 */
public class PostCommentRow
        extends PostCommentEntity {

    private static final long serialVersionUID = 1L;

    private String userLogin;

    public PostCommentRow() {
    }

    public String getUserLogin() {
        return userLogin;
    }

    public void setUserLogin(String userLogin) {
        this.userLogin = userLogin;
    }
}

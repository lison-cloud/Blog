package by.bsuir.blog.entities;

/**
 * A post row of a list page, read with its author's login and its category in one join (review G1):
 * the columns of {@code post} plus {@code u_login}, {@code c_title} and {@code c_slug}. Its
 * {@code content} may be only the start of the body (see {@code PostRepository.getPage}).
 */
public class PostRow
        extends PostEntity {

    private static final long serialVersionUID = 1L;

    private String userLogin;
    private String categoryTitle;
    private String categorySlug;

    public PostRow() {
    }

    public String getUserLogin() {
        return userLogin;
    }

    public void setUserLogin(String userLogin) {
        this.userLogin = userLogin;
    }

    public String getCategoryTitle() {
        return categoryTitle;
    }

    public void setCategoryTitle(String categoryTitle) {
        this.categoryTitle = categoryTitle;
    }

    public String getCategorySlug() {
        return categorySlug;
    }

    public void setCategorySlug(String categorySlug) {
        this.categorySlug = categorySlug;
    }
}

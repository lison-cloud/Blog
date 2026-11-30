package by.bsuir.blog.entities;

/**
 * A post row of a list page, read with its author's login and its category in one join (review G1):
 * the columns of {@code post} plus {@code u_login}, {@code c_title_en}, {@code c_title_ru} and {@code c_slug}. Its
 * {@code content} may be only the start of the body (see {@code PostRepository.getPage}).
 */
public class PostRow
        extends PostEntity {

    private static final long serialVersionUID = 1L;

    private String userLogin;
    private String categoryTitleEn;
    private String categoryTitleRu;
    private String categorySlug;

    public PostRow() {
    }

    public String getUserLogin() {
        return userLogin;
    }

    public void setUserLogin(String userLogin) {
        this.userLogin = userLogin;
    }

    public String getCategoryTitleEn() {
        return categoryTitleEn;
    }

    public void setCategoryTitleEn(String categoryTitleEn) {
        this.categoryTitleEn = categoryTitleEn;
    }

    public String getCategoryTitleRu() {
        return categoryTitleRu;
    }

    public void setCategoryTitleRu(String categoryTitleRu) {
        this.categoryTitleRu = categoryTitleRu;
    }

    public String getCategorySlug() {
        return categorySlug;
    }

    public void setCategorySlug(String categorySlug) {
        this.categorySlug = categorySlug;
    }
}

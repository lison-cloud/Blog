package by.bsuir.blog.dto;

/**
 * A category with the number of its posts that the public sees, as the sidebar lists it: the
 * columns of {@code category} and the computed column {@code posts}
 */
public class CategoryCount
        extends Category {

    private static final long serialVersionUID = 1L;

    private long posts;

    public CategoryCount() {
    }

    public long getPosts() {
        return posts;
    }

    public void setPosts(long posts) {
        this.posts = posts;
    }
}

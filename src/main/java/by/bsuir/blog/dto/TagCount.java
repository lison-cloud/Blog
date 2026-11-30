package by.bsuir.blog.dto;

import java.io.Serializable;

/**
 * A tag with the number of posts it is linked to, as the tag index and the admin's tag list show it:
 * {@code t_id}, {@code t_title} and the computed column {@code posts}
 */
public class TagCount
        implements Serializable {

    private static final long serialVersionUID = 1L;

    private long id;
    private String title;
    private long posts;

    public TagCount() {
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

    public long getPosts() {
        return posts;
    }

    public void setPosts(long posts) {
        this.posts = posts;
    }

    @Override
    public String toString() {
        return "TagCount [id=" + id + ", title=" + title + ", posts=" + posts + "]";
    }
}

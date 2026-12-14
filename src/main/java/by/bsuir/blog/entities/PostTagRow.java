package by.bsuir.blog.entities;

import java.io.Serializable;

/** One tag of one post ({@code pt_p_id} and {@code t_title}), as the tags of a list page are read */
public class PostTagRow
        implements Serializable {

    private static final long serialVersionUID = 1L;

    private long postId;
    private String tagTitle;

    public PostTagRow() {
    }

    public long getPostId() {
        return postId;
    }

    public void setPostId(long postId) {
        this.postId = postId;
    }

    public String getTagTitle() {
        return tagTitle;
    }

    public void setTagTitle(String tagTitle) {
        this.tagTitle = tagTitle;
    }
}

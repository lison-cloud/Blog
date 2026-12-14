package by.bsuir.blog.entities;

import java.io.Serializable;
import java.sql.Timestamp;

/**
 * PostEntity
 */
public class PostEntity
        implements Serializable {

    private long id;
    private String title;
    private String slug;
    private String content;

    private boolean published;
    /** Pinned by an admin to the top of the feed (while the post is visible) */
    private boolean pinned;
    /** The words of the content's text (service.util.ReadingTime), stored so that lists need not read the whole body */
    private int wordCount;
    /** The language the post is written in, {@code en} or {@code ru} (p_lang); English unless set */
    private String language = "en";
    private Timestamp publishedAt;
    private Timestamp createdAt;
    private Timestamp updatedAt;

    private long userId;

    private long categoryId;

    public PostEntity() {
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

    public String getSlug() {
        return slug;
    }

    public void setSlug(String slug) {
        this.slug = slug;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public boolean isPublished() {
        return published;
    }

    public void setPublished(boolean published) {
        this.published = published;
    }

    public boolean isPinned() {
        return pinned;
    }

    public void setPinned(boolean pinned) {
        this.pinned = pinned;
    }

    public int getWordCount() {
        return wordCount;
    }

    public void setWordCount(int wordCount) {
        this.wordCount = wordCount;
    }

    public String getLanguage() {
        return language;
    }

    public void setLanguage(String language) {
        this.language = language;
    }

    public Timestamp getPublishedAt() {
        return publishedAt;
    }

    public void setPublishedAt(Timestamp publishedAt) {
        this.publishedAt = publishedAt;
    }

    public Timestamp getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Timestamp createdAt) {
        this.createdAt = createdAt;
    }

    public Timestamp getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Timestamp updatedAt) {
        this.updatedAt = updatedAt;
    }

    public long getUserId() {
        return userId;
    }

    public void setUserId(long userId) {
        this.userId = userId;
    }

    public long getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(long categoryId) {
        this.categoryId = categoryId;
    }

    @Override
    public String toString() {
        return "PostEntity [categoryId=" + categoryId + ", content=" + content + ", createdAt=" + createdAt + ", id="
                + id + ", isPublished=" + published + ", pinned=" + pinned + ", language=" + language + ", publishedAt=" + publishedAt + ", slug=" + slug + ", title="
                + title + ", updatedAt=" + updatedAt + ", userId=" + userId + "]";
    }

    

}
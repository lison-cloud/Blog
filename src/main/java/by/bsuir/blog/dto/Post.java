package by.bsuir.blog.dto;

import java.io.Serializable;
import java.sql.Timestamp;

import java.util.List;

public class Post
        implements Serializable {

    /** The languages a post may be written in (p_lang): English and Russian, the blog's two */
    public static final String ENGLISH = "en";
    public static final String RUSSIAN = "ru";
    public static final List<String> LANGUAGES = List.of(ENGLISH, RUSSIAN);

    /** Whether the value is one of {@link #LANGUAGES} */
    public static boolean isLanguage(String value) {
        return value != null && LANGUAGES.contains(value);
    }

    private long id;
    private String title;
    private String content;
    private String slug;

    private boolean published;
    /** Published, but with a publication date still in the future: shown only to its author and admins */
    private boolean scheduled;
    /** Pinned by an admin: the feed lists it first while it is visible */
    private boolean pinned;
    /** The language it is written in, one of {@link #LANGUAGES}; English unless set */
    private String language = ENGLISH;
    private Timestamp publishedAt;
    private Timestamp createdAt;
    private Timestamp updatedAt;

    private String userLogin;

    private Category category;

    private List<String> tags;

    private List<PostComment> comments;

    /** How many approved comments the post has; set on the posts of a list page, whose comments are not read */
    private long commentCount;
    /** How many members like it (S14); set on the posts of a list page, read for its posts in one query */
    private long likeCount;
    /** Minutes to read it (service.util.ReadingTime), at least 1 */
    private int readingMinutes = 1;

    public Post() {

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

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getSlug() {
        return slug;
    }

    public void setSlug(String slug) {
        this.slug = slug;
    }

    public boolean isPublished() {
        return published;
    }

    public void setPublished(boolean published) {
        this.published = published;
    }

    /**
     * Whether the post is published with a publication date after the time it was read: until then it
     * is hidden like a draft ({@code PostVisibility}). Set by the post service, which owns the clock.
     */
    public boolean isScheduled() {
        return scheduled;
    }

    public void setScheduled(boolean scheduled) {
        this.scheduled = scheduled;
    }

    public boolean isPinned() {
        return pinned;
    }

    public void setPinned(boolean pinned) {
        this.pinned = pinned;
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

    public String getUserLogin() {
        return userLogin;
    }

    public void setUserLogin(String userLogin) {
        this.userLogin = userLogin;
    }

    public Category getCategory() {
        return category;
    }

    public void setCategory(Category category) {
        this.category = category;
    }

    public List<String> getTags() {
        return tags;
    }

    public void setTags(List<String> tags) {
        this.tags = tags;
    }

    public List<PostComment> getComments() {
        return comments;
    }

    public void setComments(List<PostComment> comments) {
        this.comments = comments;
    }

    public int getReadingMinutes() {
        return readingMinutes;
    }

    public void setReadingMinutes(int readingMinutes) {
        this.readingMinutes = readingMinutes;
    }

    public long getLikeCount() {
        return likeCount;
    }

    public void setLikeCount(long likeCount) {
        this.likeCount = likeCount;
    }

    public long getCommentCount() {
        return commentCount;
    }

    public void setCommentCount(long commentCount) {
        this.commentCount = commentCount;
    }

    @Override
    public String toString() {
        return "Post [category=" + category + ", comments=" + comments + ", content=" + content + ", createdAt="
                + createdAt + ", id=" + id + ", published=" + published + ", scheduled=" + scheduled + ", pinned=" + pinned + ", language=" + language + ", publishedAt=" + publishedAt + ", slug="
                + slug + ", commentCount=" + commentCount + ", tags=" + tags + ", title=" + title + ", updatedAt=" + updatedAt + ", userLogin=" + userLogin
                + "]";
    }

    

    

}

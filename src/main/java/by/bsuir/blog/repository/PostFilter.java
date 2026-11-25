package by.bsuir.blog.repository;

import java.sql.Timestamp;

/**
 * Which posts a list shows, for {@link PostRepository#getPage} and {@link PostRepository#count}:
 * immutable; each {@code with...} method returns a copy with one more condition, and all conditions
 * must hold. Start from {@link #published(Timestamp)} for public lists or {@link #any()} for an author's own
 * list.
 */
public final class PostFilter {

    private final Timestamp liveAt;
    private final long ownerId;
    private final String authorLogin;
    private final String categorySlug;
    private final String tagTitle;
    private final String text;

    private PostFilter(Timestamp liveAt, long ownerId, String authorLogin, String categorySlug,
            String tagTitle, String text) {
        this.liveAt = liveAt;
        this.ownerId = ownerId;
        this.authorLogin = authorLogin;
        this.categorySlug = categorySlug;
        this.tagTitle = tagTitle;
        this.text = text;
    }

    /**
     * Only the posts that the public sees at {@code now}: published, with a publication date that is
     * not after {@code now}. A published post with a later date is scheduled and hidden until then.
     * The caller passes its clock's time, so that the database's clock plays no part.
     */
    public static PostFilter published(Timestamp now) {
        return new PostFilter(now, 0, null, null, null, null);
    }

    /** Every post, drafts and scheduled posts included */
    public static PostFilter any() {
        return new PostFilter(null, 0, null, null, null, null);
    }

    /**
     * Also the posts of the user with this id that the public does not see (their drafts and scheduled
     * posts): what that user may see besides the published posts. Ids of 0 or less add nothing (an
     * anonymous viewer).
     */
    public PostFilter withOwner(long userId) {
        return new PostFilter(this.liveAt, userId, this.authorLogin, this.categorySlug, this.tagTitle,
                this.text);
    }

    /** Only the posts of the user with this login */
    public PostFilter withAuthor(String login) {
        return new PostFilter(this.liveAt, this.ownerId, login, this.categorySlug, this.tagTitle, this.text);
    }

    /** Only the posts in the category with this slug */
    public PostFilter withCategory(String slug) {
        return new PostFilter(this.liveAt, this.ownerId, this.authorLogin, slug, this.tagTitle, this.text);
    }

    /** Only the posts that have the tag with this title */
    public PostFilter withTag(String title) {
        return new PostFilter(this.liveAt, this.ownerId, this.authorLogin, this.categorySlug, title, this.text);
    }

    /**
     * Only the posts whose title or body contains this text, ignoring case; the text is matched as
     * typed ({@code %} and {@code _} are not wildcards)
     */
    public PostFilter withText(String text) {
        return new PostFilter(this.liveAt, this.ownerId, this.authorLogin, this.categorySlug, this.tagTitle,
                text);
    }

    /** The time at which the posts must be visible to the public; null for posts in any state */
    public Timestamp getLiveAt() {
        return liveAt;
    }

    /** The user whose unpublished posts are included too; 0 for none */
    public long getOwnerId() {
        return ownerId;
    }

    /** Null for any author */
    public String getAuthorLogin() {
        return authorLogin;
    }

    /** Null for any category */
    public String getCategorySlug() {
        return categorySlug;
    }

    /** Null for any tag */
    public String getTagTitle() {
        return tagTitle;
    }

    /** Null for any text */
    public String getText() {
        return text;
    }
}

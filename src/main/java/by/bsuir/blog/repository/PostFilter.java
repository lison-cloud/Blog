package by.bsuir.blog.repository;

import java.sql.Timestamp;

/**
 * Which posts a list shows, for {@link PostRepository#getPage} and {@link PostRepository#count}:
 * immutable; each {@code with...} (or {@code relatedTo}) method returns a copy with one more
 * condition, and all conditions must hold. Start from {@link #published(Timestamp)} for public lists or {@link #any()} for an author's own
 * list.
 */
public final class PostFilter {

    private Timestamp liveAt;
    private long ownerId;
    private String authorLogin;
    private String categorySlug;
    private String tagTitle;
    private String text;
    private String language;
    private long relatedTo;
    private boolean pinnedFirst;
    private long savedBy;
    private Timestamp publishedFrom;
    private Timestamp publishedBefore;

    private PostFilter(Timestamp liveAt) {
        this.liveAt = liveAt;
    }

    /** A copy to add one condition to; the fields of a filter are never changed once it is returned */
    private PostFilter copy() {
        PostFilter copy = new PostFilter(this.liveAt);
        copy.ownerId = this.ownerId;
        copy.authorLogin = this.authorLogin;
        copy.categorySlug = this.categorySlug;
        copy.tagTitle = this.tagTitle;
        copy.text = this.text;
        copy.language = this.language;
        copy.relatedTo = this.relatedTo;
        copy.pinnedFirst = this.pinnedFirst;
        copy.savedBy = this.savedBy;
        copy.publishedFrom = this.publishedFrom;
        copy.publishedBefore = this.publishedBefore;
        return copy;
    }

    /**
     * Only the posts that the public sees at {@code now}: published, with a publication date that is
     * not after {@code now}. A published post with a later date is scheduled and hidden until then.
     * The caller passes its clock's time, so that the database's clock plays no part.
     */
    public static PostFilter published(Timestamp now) {
        return new PostFilter(now);
    }

    /** Every post, drafts and scheduled posts included */
    public static PostFilter any() {
        return new PostFilter(null);
    }

    /**
     * Also the posts of the user with this id that the public does not see (their drafts and scheduled
     * posts): what that user may see besides the published posts. Ids of 0 or less add nothing (an
     * anonymous viewer).
     */
    public PostFilter withOwner(long userId) {
        PostFilter filter = copy();
        filter.ownerId = userId;
        return filter;
    }

    /** Only the posts of the user with this login */
    public PostFilter withAuthor(String login) {
        PostFilter filter = copy();
        filter.authorLogin = login;
        return filter;
    }

    /** Only the posts in the category with this slug */
    public PostFilter withCategory(String slug) {
        PostFilter filter = copy();
        filter.categorySlug = slug;
        return filter;
    }

    /** Only the posts that have the tag with this title */
    public PostFilter withTag(String title) {
        PostFilter filter = copy();
        filter.tagTitle = title;
        return filter;
    }

    /**
     * Only the posts whose title or body contains this text, ignoring case; the text is matched as
     * typed ({@code %} and {@code _} are not wildcards)
     */
    public PostFilter withText(String text) {
        PostFilter filter = copy();
        filter.text = text;
        return filter;
    }

    /** Only the posts written in this language ({@code en} or {@code ru}, S9); null for any language */
    public PostFilter withLanguage(String language) {
        PostFilter filter = copy();
        filter.language = language;
        return filter;
    }

    /**
     * Only the posts related to the post with this id: in its category or sharing at least one of its
     * tags, the post itself left out
     */
    public PostFilter relatedTo(long postId) {
        PostFilter filter = copy();
        filter.relatedTo = postId;
        return filter;
    }

    /**
     * Only the posts published at or after {@code from} and before {@code before} (an archive month:
     * its first moment and the next month's); posts without a publication date (drafts) are left out.
     * Either may be null for no bound.
     */
    public PostFilter publishedBetween(Timestamp from, Timestamp before) {
        PostFilter filter = copy();
        filter.publishedFrom = from;
        filter.publishedBefore = before;
        return filter;
    }

    /**
     * The same posts, the pinned ones first (then newest first, as always): the feed's order. Every
     * post is still counted and paged once, so the pinned posts fill the start of page 1 (and go on
     * to page 2 only if there are more than a page of them), and the other posts follow them.
     */
    public PostFilter pinnedFirst() {
        PostFilter filter = copy();
        filter.pinnedFirst = true;
        return filter;
    }

    /**
     * Only the posts the user with this id saved for later (S14), in the order they were saved, the
     * newest first (instead of the publication date)
     */
    public PostFilter savedBy(long userId) {
        PostFilter filter = copy();
        filter.savedBy = userId;
        return filter;
    }

    /** The user whose saved posts are listed; 0 for any post */
    public long getSavedBy() {
        return savedBy;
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

    /** Null for any language */
    public String getLanguage() {
        return language;
    }

    /** The first publication date of the posts; null for any */
    public Timestamp getPublishedFrom() {
        return publishedFrom;
    }

    /** The publication date the posts are before; null for any */
    public Timestamp getPublishedBefore() {
        return publishedBefore;
    }

    /** Whether the pinned posts come first */
    public boolean isPinnedFirst() {
        return pinnedFirst;
    }

    /** The post whose related posts are wanted; 0 for any post */
    public long getRelatedTo() {
        return relatedTo;
    }
}

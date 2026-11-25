package by.bsuir.blog.repository;

/**
 * Which posts a list shows, for {@link PostRepository#getPage} and {@link PostRepository#count}:
 * immutable; each {@code with...} method returns a copy with one more condition, and all conditions
 * must hold. Start from {@link #published()} for public lists or {@link #any()} for an author's own
 * list.
 */
public final class PostFilter {

    private final boolean publishedOnly;
    private final long ownerId;
    private final String authorLogin;
    private final String categorySlug;
    private final String tagTitle;
    private final String text;

    private PostFilter(boolean publishedOnly, long ownerId, String authorLogin, String categorySlug,
            String tagTitle, String text) {
        this.publishedOnly = publishedOnly;
        this.ownerId = ownerId;
        this.authorLogin = authorLogin;
        this.categorySlug = categorySlug;
        this.tagTitle = tagTitle;
        this.text = text;
    }

    /** Published posts only */
    public static PostFilter published() {
        return new PostFilter(true, 0, null, null, null, null);
    }

    /** Every post, drafts included */
    public static PostFilter any() {
        return new PostFilter(false, 0, null, null, null, null);
    }

    /**
     * Also the posts of the user with this id that are not published (their drafts): what that user
     * may see besides the published posts. Ids of 0 or less add nothing (an anonymous viewer).
     */
    public PostFilter withOwner(long userId) {
        return new PostFilter(this.publishedOnly, userId, this.authorLogin, this.categorySlug, this.tagTitle,
                this.text);
    }

    /** Only the posts of the user with this login */
    public PostFilter withAuthor(String login) {
        return new PostFilter(this.publishedOnly, this.ownerId, login, this.categorySlug, this.tagTitle, this.text);
    }

    /** Only the posts in the category with this slug */
    public PostFilter withCategory(String slug) {
        return new PostFilter(this.publishedOnly, this.ownerId, this.authorLogin, slug, this.tagTitle, this.text);
    }

    /** Only the posts that have the tag with this title */
    public PostFilter withTag(String title) {
        return new PostFilter(this.publishedOnly, this.ownerId, this.authorLogin, this.categorySlug, title, this.text);
    }

    /**
     * Only the posts whose title or body contains this text, ignoring case; the text is matched as
     * typed ({@code %} and {@code _} are not wildcards)
     */
    public PostFilter withText(String text) {
        return new PostFilter(this.publishedOnly, this.ownerId, this.authorLogin, this.categorySlug, this.tagTitle,
                text);
    }

    public boolean isPublishedOnly() {
        return publishedOnly;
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

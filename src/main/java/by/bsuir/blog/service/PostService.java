package by.bsuir.blog.service;

import java.util.List;
import java.util.Optional;

import by.bsuir.blog.dto.AuthorCounts;
import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.dto.Sidebar;
import by.bsuir.blog.dto.Sitemap;
import by.bsuir.blog.dto.TagCount;
import by.bsuir.blog.service.exception.PostServiceException;
import by.bsuir.blog.service.exception.ValidationException;

public interface PostService {

    /**
     * Page {@code page} (from 1) of the published posts, newest first, each with its author, category,
     * tags and numbers of comments and likes; empty if there is no such page (page 1 always exists, possibly
     * with no posts).
     * <p>
     * The lists take a {@code language} (S9): {@code en} or {@code ru} lists only the posts written in
     * it, null lists every post; any other value is a {@link ValidationException}. The methods
     * without it list every language.
     */
    Optional<Page<Post>> getLatestPost(String language, int page) throws ValidationException, PostServiceException;

    /** {@link #getLatestPost(String, int)} in every language */
    default Optional<Page<Post>> getLatestPost(int page) throws ValidationException, PostServiceException {
        return getLatestPost(null, page);
    }

    /**
     * Page {@code page} of the feed: the published posts as {@link #getLatestPost} lists them, but the
     * pinned ones first. Every post is counted and paged once, so the pinned posts open page 1 (they
     * spill onto page 2 only if there are more than a page of them) and the others follow, newest
     * first. A pinned draft or scheduled post is not listed until the public may see it.
     */
    Optional<Page<Post>> getFeed(String language, int page) throws ValidationException, PostServiceException;

    /** {@link #getFeed(String, int)} in every language */
    default Optional<Page<Post>> getFeed(int page) throws ValidationException, PostServiceException {
        return getFeed(null, page);
    }

    /**
     * Pins the post with this id to the top of the feed, or unpins it; nothing else of it changes.
     *
     * @return false if there is no such post
     */
    boolean setPinned(long postId, boolean pinned) throws ValidationException, PostServiceException;

    /** Page {@code page} of the published posts with this tag (by title); empty if there is no such page */
    Optional<Page<Post>> getTagPost(String tag, String language, int page) throws ValidationException, PostServiceException;

    default Optional<Page<Post>> getTagPost(String tag, int page) throws ValidationException, PostServiceException {
        return getTagPost(tag, null, page);
    }

    /**
     * Page {@code page} of the published posts of a month (UTC, as every date), newest first; empty if
     * there is no such page. A month without visible posts has one empty page.
     *
     * @throws ValidationException
     *             if the year is not from {@link #MIN_YEAR} to {@link #MAX_YEAR} or the month not from
     *             1 to 12
     */
    Optional<Page<Post>> getMonthPost(int year, int month, String language, int page)
            throws ValidationException, PostServiceException;

    default Optional<Page<Post>> getMonthPost(int year, int month, int page)
            throws ValidationException, PostServiceException {
        return getMonthPost(year, month, null, page);
    }

    /** The years an archive month may have: those a DATETIME column holds */
    int MIN_YEAR = 1000;
    int MAX_YEAR = 9999;

    /** Page {@code page} of the published posts in this category (by slug); empty if there is no such page */
    Optional<Page<Post>> getCategoryPost(String categorySlug, String language, int page)
            throws ValidationException, PostServiceException;

    default Optional<Page<Post>> getCategoryPost(String categorySlug, int page)
            throws ValidationException, PostServiceException {
        return getCategoryPost(categorySlug, null, page);
    }

    /**
     * Page {@code page} of the posts whose title or text contains {@code text}, ignoring case, newest
     * first: the published posts, and the viewer's own drafts and scheduled posts. The text is
     * matched as typed ({@code %} and {@code _} are no wildcards); it is trimmed and cut to
     * {@link #MAX_SEARCH_LENGTH} characters. Empty if there is no such page.
     *
     * @param viewerId
     *            the id of the logged-in user, 0 for an anonymous reader
     * @throws ValidationException
     *             if the text is null or blank
     */
    Optional<Page<Post>> search(String text, long viewerId, String language, int page)
            throws ValidationException, PostServiceException;

    default Optional<Page<Post>> search(String text, long viewerId, int page)
            throws ValidationException, PostServiceException {
        return search(text, viewerId, null, page);
    }

    /** The longest search text; a longer one is cut */
    int MAX_SEARCH_LENGTH = 100;

    /**
     * The posts the user commented on, each once and newest first, with the title, slug, author,
     * published flag and that user's comments on it; drafts and comments waiting for approval
     * included, which the caller filters with {@code PostVisibility} and {@code CommentVisibility}
     */
    List<Post> getWithUserComment(long userId) throws ValidationException, PostServiceException;

    /**
     * Page {@code page} of every post of the user, drafts included, newest first (a draft by its
     * creation date); for the user's own list. Empty if there is no such page; an unknown login has
     * one empty page.
     */
    Optional<Page<Post>> getUserPost(String login, String language, int page)
            throws ValidationException, PostServiceException;

    default Optional<Page<Post>> getUserPost(String login, int page) throws ValidationException, PostServiceException {
        return getUserPost(login, null, page);
    }

    /** Page {@code page} of the user's published posts; as {@link #getUserPost} otherwise */
    Optional<Page<Post>> getPublishedUserPost(String login, String language, int page)
            throws ValidationException, PostServiceException;

    default Optional<Page<Post>> getPublishedUserPost(String login, int page)
            throws ValidationException, PostServiceException {
        return getPublishedUserPost(login, null, page);
    }

    /**
     * Page {@code page} of the posts the user saved for later (S14), the newest saved first, as the
     * other lists give them: only those the user may still see (the ones the public sees, and their
     * own), so that a post that became a draft again, or is scheduled, is left out until the public
     * may see it again; in {@code language} if not null. Empty if there is no such page.
     */
    Optional<Page<Post>> getSavedPost(long userId, String language, int page)
            throws ValidationException, PostServiceException;

    /**
     * The numbers an author page shows, counted as its viewer may see them, in one query: the
     * author's posts as their "Posts" tab lists them (all of them for the author, the ones the public
     * sees for everyone else), and their comments on the posts the viewer may open (those the public
     * sees and the viewer's own; every post for an admin), as the "Comments" tab lists them. Drafts and
     * scheduled posts are therefore never counted for another reader, and comments waiting for
     * approval only for the author and admins.
     *
     * @param viewerId
     *            the id of the logged-in user, 0 for an anonymous reader
     * @param viewerIsAdmin
     *            whether the viewer is an admin, who may open every post
     */
    AuthorCounts getAuthorCounts(long authorId, long viewerId, boolean viewerIsAdmin)
            throws ValidationException, PostServiceException;

    /**
     * The tag index: every tag that at least one visible post has (published, dated now or earlier),
     * with the number of such posts, by title, in one query. Tags of drafts and scheduled posts only
     * are left out, so the index does not reveal them.
     */
    List<TagCount> getTagIndex() throws PostServiceException;

    Optional<Post> getBySlug(String slug) throws ValidationException, PostServiceException;

    /**
     * What the sidebar shows, counting only the posts the public sees now (published, dated now or
     * earlier): the categories with such posts, the {@link #SIDEBAR_TAGS} most used tags and the
     * months with posts, each with its number of posts. Three queries, read anew for every page that
     * shows it, so that it is never out of date (a scheduled post appears in it at its date).
     */
    Sidebar getSidebar() throws PostServiceException;

    /** How many tags the sidebar lists at most; the tag index lists them all */
    int SIDEBAR_TAGS = 10;

    /**
     * What the sitemap lists, counting only what the public sees now (published, dated now or
     * earlier), in four queries whatever the number of posts: the newest {@link #SITEMAP_POSTS} posts
     * by their last change, the categories and tags that have such posts, and the months with posts.
     * Drafts and scheduled posts, and categories, tags and months that only they have, are left out.
     */
    Sitemap getSitemap() throws PostServiceException;

    /**
     * How many posts the sitemap lists at most: a sitemap file may hold 50,000 addresses, and the
     * fixed pages, categories, tags and months take some of them
     */
    int SITEMAP_POSTS = 45000;

    /**
     * Up to {@link #RELATED_POSTS} posts related to the post with this id, newest first: visible to
     * the public (published, dated now or earlier), in its category or sharing at least one of its
     * tags, the post itself left out; in one query. Each has its title, slug, author, category and
     * dates, but no tags or comments.
     */
    List<Post> getRelated(long postId) throws ValidationException, PostServiceException;

    /** How many related posts are shown under a post at most */
    int RELATED_POSTS = 5;

    /** The post with this id, with its author, category, tags and comments; empty if there is none */
    Optional<Post> getById(long postId) throws ValidationException, PostServiceException;

    /** Stores a new post; its slug is made from the title, and {@code post} gets the id and the slug */
    void save(Post post) throws ValidationException, PostServiceException;

    void update(Post post) throws ValidationException, PostServiceException;

    void delete(long postId) throws ValidationException, PostServiceException;
}

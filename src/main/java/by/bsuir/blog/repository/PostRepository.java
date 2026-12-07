package by.bsuir.blog.repository;

import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

import by.bsuir.blog.dto.AuthorCounts;
import by.bsuir.blog.dto.MonthCount;
import by.bsuir.blog.dto.SitemapPost;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.entities.PostRow;
import by.bsuir.blog.repository.exception.PostRepositoryException;

public interface PostRepository
        extends BaseRepository<PostEntity> {

    Optional<PostEntity> getByTitle(String title) throws PostRepositoryException;

    Optional<PostEntity> getBySlug(String slug) throws PostRepositoryException;

    /**
     * The posts the user with this id commented on, each once, newest first, with their authors' logins and their
     * categories in one query; the content is cut as {@link #getPage} cuts it
     */
    List<PostRow> getPostWithUserComment(long userId) throws PostRepositoryException;

    /** Every post of the user, drafts included, newest first */
    List<PostEntity> getByUserId(Object userId) throws PostRepositoryException;

    /**
     * One page of the posts that pass the filter, each with its author's login and its category, in
     * one query: newest first by publication date (a draft by its creation date), then by id, so that
     * consecutive pages neither repeat nor skip a post; with {@link PostFilter#pinnedFirst()} the
     * pinned posts before the others. The content is cut to the first
     * {@link #LIST_CONTENT_LENGTH} characters, enough for an excerpt.
     *
     * @param offset
     *            how many posts to skip, 0 or more
     * @param limit
     *            how many to return at most, 1 or more
     */
    List<PostRow> getPage(PostFilter filter, long offset, int limit) throws PostRepositoryException;

    /**
     * Writes the pinned flag of {@code post} to the row with its id; its other columns keep their
     * values (an edit of the post running at the same time is not overwritten)
     */
    void updatePinned(PostEntity post) throws PostRepositoryException;

    /**
     * Every month (UTC) in which posts that the public sees at {@code liveAt} were published, with
     * their number, newest first, in one query
     */
    List<MonthCount> getMonthCounts(Timestamp liveAt) throws PostRepositoryException;

    /**
     * The numbers of the posts of the user with this id that pass {@code posts}, and of their comments
     * on posts that pass {@code commentedPosts}, in one query. Only the filters' visibility is read
     * ({@link PostFilter#published}, {@link PostFilter#withOwner} or {@link PostFilter#any}); their other
     * conditions are ignored.
     *
     * @param waitingComments
     *            whether comments that wait for approval are counted too (for their author and admins);
     *            if not, only approved ones
     */
    AuthorCounts countByAuthor(long userId, PostFilter posts, PostFilter commentedPosts, boolean waitingComments)
            throws PostRepositoryException;

    /**
     * The newest {@code limit} posts that the public sees at {@code liveAt}, each with its slug and the
     * later of its publication and update dates, the most recently changed first, in one query
     */
    List<SitemapPost> getSitemapPosts(Timestamp liveAt, int limit) throws PostRepositoryException;

    /** How many posts pass the filter */
    long count(PostFilter filter) throws PostRepositoryException;

    /** How much of a post's body {@link #getPage} reads */
    int LIST_CONTENT_LENGTH = 2000;

}

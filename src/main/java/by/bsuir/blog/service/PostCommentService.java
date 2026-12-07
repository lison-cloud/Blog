package by.bsuir.blog.service;

import java.util.List;
import java.util.Optional;

import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.PostComment;
import by.bsuir.blog.service.exception.PostCommentServiceException;
import by.bsuir.blog.service.exception.ValidationException;

/**
 * Comments and their moderation (decision 11): a member's comments wait for an admin's approval
 * until an admin has approved one of them; after that they appear at once. Writers' and admins'
 * comments are never held.
 */
public interface PostCommentService {

    /**
     * Every comment on the post, oldest first, the waiting ones included ({@link PostComment#isApproved}
     * false), which the caller shows only to whom {@code security.CommentVisibility} allows
     */
    List<PostComment> getPostComment(long postId) throws ValidationException, PostCommentServiceException;

    /**
     * Stores a new comment of the user {@code comment.getUserId()} on the post, dated now. It is
     * approved at once if the author is trusted (a writer or an admin) or already has an approved
     * comment, and waits for an admin's approval otherwise.
     *
     * @param trusted
     *            whether the author's role is writer or admin, whose comments are never held
     * @return true if the comment waits for approval, false if everyone sees it now
     * @throws ValidationException
     *             if the text is null or blank, or an id is not positive
     */
    boolean save(PostComment comment, long postId, boolean trusted)
            throws ValidationException, PostCommentServiceException;

    /** The comment with this id, with its author; empty if there is none */
    Optional<PostComment> getById(long commentId) throws ValidationException, PostCommentServiceException;

    /**
     * Replaces the text of the comment with this id and dates the change now ({@code updatedAt}); the
     * author, the post, the publication date and the approval are kept (load, modify, save): an
     * approved comment stays approved, a waiting one keeps waiting. The caller checks that the user
     * asking is its author.
     *
     * @return false, and nothing changed, if there is no such comment
     * @throws ValidationException
     *             if the text is null or blank, as for a new comment
     */
    boolean update(long commentId, String text) throws ValidationException, PostCommentServiceException;

    void delete(long commentId) throws ValidationException, PostCommentServiceException;

    /**
     * Page {@code page} (from 1) of the comments that wait for approval, oldest first, each with its
     * author's login and its post's title and slug; empty if there is no such page (page 1 always
     * exists, possibly with no comments). Two queries.
     */
    Optional<Page<PostComment>> getWaiting(int page) throws PostCommentServiceException;

    /**
     * Approves the waiting comment with this id: everyone sees it from now on, and its author's later
     * comments appear at once. Their other waiting comments keep waiting for the admin's decision.
     *
     * @return the comment, approved; empty if no comment with this id waits (there is none, or it was
     *         approved already)
     */
    Optional<PostComment> approve(long commentId) throws ValidationException, PostCommentServiceException;

    /**
     * Deletes the comment with this id if it waits for approval
     *
     * @return the deleted comment; empty, and nothing deleted, if no comment with this id waits
     */
    Optional<PostComment> deleteWaiting(long commentId) throws ValidationException, PostCommentServiceException;
}

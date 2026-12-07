package by.bsuir.blog.service;

import java.util.List;
import java.util.Optional;

import by.bsuir.blog.dto.PostComment;
import by.bsuir.blog.service.exception.PostCommentServiceException;
import by.bsuir.blog.service.exception.ValidationException;

public interface PostCommentService {

    List<PostComment> getPostComment(long postId) throws ValidationException, PostCommentServiceException;

    void save(PostComment postComment, long postId) throws ValidationException, PostCommentServiceException;

    /** The comment with this id, with its author; empty if there is none */
    Optional<PostComment> getById(long commentId) throws ValidationException, PostCommentServiceException;

    /**
     * Replaces the text of the comment with this id and dates the change now ({@code updatedAt}); the
     * author, the post and the publication date are kept (load, modify, save). The caller checks that
     * the user asking is its author.
     *
     * @return false, and nothing changed, if there is no such comment
     * @throws ValidationException
     *             if the text is null or blank, as for a new comment
     */
    boolean update(long commentId, String text) throws ValidationException, PostCommentServiceException;

    void delete(long commentId) throws ValidationException, PostCommentServiceException;
}
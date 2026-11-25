package by.bsuir.blog.service;

import java.util.List;
import java.util.Optional;

import by.bsuir.blog.dto.PostComment;
import by.bsuir.blog.service.exception.PostCommentServiceException;
import by.bsuir.blog.service.exception.ValidationException;

public interface PostCommentService {

    List<PostComment> getPostComment(long postId) throws ValidationException, PostCommentServiceException;

    List<PostComment> getPostUserComment(long postId, String login)
            throws ValidationException, PostCommentServiceException;

    void save(PostComment postComment, long postId) throws ValidationException, PostCommentServiceException;

    /**
     * Stores the comment on the post with this slug.
     *
     * @return false, and nothing is stored, if no post has the slug
     */
    boolean save(PostComment postComment, String postSlug) throws ValidationException, PostCommentServiceException;

    /** The comment with this id, with its author; empty if there is none */
    Optional<PostComment> getById(long commentId) throws ValidationException, PostCommentServiceException;

    void update(PostComment postComment) throws ValidationException, PostCommentServiceException;

    void delete(long commentId) throws ValidationException, PostCommentServiceException;
}
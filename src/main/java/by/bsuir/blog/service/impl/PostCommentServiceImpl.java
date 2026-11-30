package by.bsuir.blog.service.impl;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import by.bsuir.blog.dto.PostComment;
import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.entities.PostEntity;
import by.bsuir.blog.repository.PostCommentRepository;
import by.bsuir.blog.repository.PostRepository;
import by.bsuir.blog.repository.exception.PostCommentRepositoryException;
import by.bsuir.blog.repository.exception.RepositoryException;
import by.bsuir.blog.service.PostCommentService;
import by.bsuir.blog.service.exception.PostCommentServiceException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.service.util.ValidationUtil;

public class PostCommentServiceImpl
        implements PostCommentService {

    private final PostRepository postRepository;
    private final PostCommentRepository postCommentRepository;

    public PostCommentServiceImpl(PostRepository postRepository, PostCommentRepository postCommentRepository) {
        this.postRepository = postRepository;
        this.postCommentRepository = postCommentRepository;
    }

    @Override
    public List<PostComment> getPostComment(long postId) throws ValidationException, PostCommentServiceException {
        ValidationUtil.isZeroOrLess(postId);
        try {
            return this.postCommentRepository.getByPostId(postId).stream()
                    .map(this::convertToPostComment)
                    .collect(Collectors.toList());
        } catch (PostCommentRepositoryException e) {
            throw new PostCommentServiceException(e);
        }
    }

    @Override
    public List<PostComment> getPostUserComment(long postId, String login)
            throws ValidationException, PostCommentServiceException {
        ValidationUtil.isZeroOrLess(postId);
        ValidationUtil.isPresented(login);

        try {
            return this.postCommentRepository.getByPostIdAndUserLogin(postId, login).stream()
                    .map(this::convertToPostComment).collect(Collectors.toList());
        } catch (PostCommentRepositoryException e) {
            throw new PostCommentServiceException(e);
        }
    }

    private PostComment convertToPostComment(PostCommentEntity entity) {
        PostComment comment = new PostComment();
        comment.setId(entity.getId());
        comment.setText(entity.getText());
        comment.setPublishedAt(entity.getPublishedAt());
        comment.setUserLogin(entity.getUserLogin());
        return comment;
    }

    private PostCommentEntity convertPostCommentEntity(PostComment comment) {
        PostCommentEntity entity = new PostCommentEntity();
        entity.setId(comment.getId());
        entity.setUserLogin(comment.getUserLogin());
        entity.setText(comment.getText());
        return entity;
    }

    @Override
    public void save(PostComment comment, long postId) throws ValidationException, PostCommentServiceException {
        ValidationUtil.isPresented(comment);
        ValidationUtil.isNotBlank(comment.getText());
        ValidationUtil.isZeroOrLess(postId);

        PostCommentEntity entity = this.convertPostCommentEntity(comment);
        entity.setPostId(postId);
        this.save0(entity);
    }

    @Override
    public boolean save(PostComment comment, String postSlug) throws ValidationException, PostCommentServiceException {
        ValidationUtil.isPresented(comment);
        ValidationUtil.isNotBlank(comment.getText());
        ValidationUtil.isZeroLength(postSlug);

        PostCommentEntity entity = this.convertPostCommentEntity(comment);
        Optional<PostEntity> post;
        try {
            post = this.postRepository.getBySlug(postSlug);
        } catch (RepositoryException e) {
            throw new PostCommentServiceException(e);
        }
        if (!post.isPresent()) {
            return false;
        }
        entity.setPostId(post.get().getId());
        this.save0(entity);
        return true;
    }

    private void save0(PostCommentEntity entity) throws PostCommentServiceException {
        entity.setPublishedAt(
                new Timestamp(Instant.now().toEpochMilli()));
        try {
            this.postCommentRepository.add(entity);
        } catch (RepositoryException e) {
            throw new PostCommentServiceException(e);
        }
    }

    /**
     * Changes the text of the stored comment with the id of {@code comment}; its post, author and
     * date are kept, whatever {@code comment} carries
     *
     * @throws PostCommentServiceException if no comment has that id
     */
    @Override
    public void update(PostComment comment) throws ValidationException, PostCommentServiceException {
        ValidationUtil.isPresented(comment);
        ValidationUtil.isZeroOrLess(comment.getId());
        ValidationUtil.isZeroLength(comment.getText());

        try {
            // load, modify, save: the columns not changed here keep the values just read
            PostCommentEntity entity = this.postCommentRepository.find(comment.getId()).orElseThrow(
                    () -> new PostCommentServiceException("no comment with id " + comment.getId()));
            entity.setText(comment.getText());
            this.postCommentRepository.update(entity);
        } catch (RepositoryException e) {
            throw new PostCommentServiceException(e);
        }
    }

    @Override
    public Optional<PostComment> getById(long commentId) throws ValidationException, PostCommentServiceException {
        ValidationUtil.isZeroOrLess(commentId);
        try {
            return this.postCommentRepository.find(commentId).map(this::convertToPostComment);
        } catch (RepositoryException e) {
            throw new PostCommentServiceException(e);
        }
    }

    @Override
    public void delete(long commentId) throws ValidationException, PostCommentServiceException {
        ValidationUtil.isZeroOrLess(commentId);
        try {
            this.postCommentRepository.removeById(commentId);
        } catch (RepositoryException e) {
            throw new PostCommentServiceException(e);
        }
    }

}

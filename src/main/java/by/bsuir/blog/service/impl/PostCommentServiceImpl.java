package by.bsuir.blog.service.impl;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import by.bsuir.blog.dto.PostComment;
import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.repository.PostCommentRepository;
import by.bsuir.blog.repository.exception.PostCommentRepositoryException;
import by.bsuir.blog.repository.exception.RepositoryException;
import by.bsuir.blog.service.PostCommentService;
import by.bsuir.blog.service.exception.PostCommentServiceException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.service.util.ValidationUtil;

public class PostCommentServiceImpl
        implements PostCommentService {

    private final PostCommentRepository postCommentRepository;

    public PostCommentServiceImpl(PostCommentRepository postCommentRepository) {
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

    private void save0(PostCommentEntity entity) throws PostCommentServiceException {
        entity.setPublishedAt(
                new Timestamp(Instant.now().toEpochMilli()));
        try {
            this.postCommentRepository.add(entity);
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

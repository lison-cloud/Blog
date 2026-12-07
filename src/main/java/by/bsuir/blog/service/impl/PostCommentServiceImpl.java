package by.bsuir.blog.service.impl;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.PostComment;
import by.bsuir.blog.entities.PostCommentEntity;
import by.bsuir.blog.entities.PostCommentRow;
import by.bsuir.blog.entities.QueuedCommentRow;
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
                    .map(PostCommentServiceImpl::convertToPostComment)
                    .collect(Collectors.toList());
        } catch (PostCommentRepositoryException e) {
            throw new PostCommentServiceException(e);
        }
    }

    /** The comment as it is shown, with its author's id and login */
    private static PostComment convertToPostComment(PostCommentRow row) {
        PostComment comment = new PostComment();
        comment.setId(row.getId());
        comment.setText(row.getText());
        comment.setPublishedAt(row.getPublishedAt());
        comment.setUpdatedAt(row.getUpdatedAt());
        comment.setPostId(row.getPostId());
        comment.setUserId(row.getUserId());
        comment.setUserLogin(row.getUserLogin());
        comment.setApproved(row.isApproved());
        return comment;
    }

    /** The row to insert: the author by id; a login in {@code comment} is ignored */
    private PostCommentEntity convertPostCommentEntity(PostComment comment) {
        PostCommentEntity entity = new PostCommentEntity();
        entity.setId(comment.getId());
        entity.setUserId(comment.getUserId());
        entity.setText(comment.getText());
        return entity;
    }

    @Override
    public boolean save(PostComment comment, long postId, boolean trusted)
            throws ValidationException, PostCommentServiceException {
        ValidationUtil.isPresented(comment);
        ValidationUtil.isNotBlank(comment.getText());
        ValidationUtil.isZeroOrLess(postId);
        ValidationUtil.isZeroOrLess(comment.getUserId());

        PostCommentEntity entity = this.convertPostCommentEntity(comment);
        entity.setPostId(postId);
        entity.setPublishedAt(new Timestamp(Instant.now().toEpochMilli()));
        try {
            // decided when it is sent, from what is stored: a member is known once an admin has approved
            // one of their comments, so no flag of the user has to be kept in step with the comments
            entity.setApproved(trusted || this.postCommentRepository.hasApproved(comment.getUserId()));
            this.postCommentRepository.add(entity);
        } catch (RepositoryException e) {
            throw new PostCommentServiceException(e);
        }
        return !entity.isApproved();
    }

    @Override
    public Optional<Page<PostComment>> getWaiting(int page) throws PostCommentServiceException {
        try {
            long total = this.postCommentRepository.countWaiting();
            if (!Page.exists(page, total)) {
                return Optional.empty();
            }
            List<PostComment> comments = new ArrayList<>();
            for (QueuedCommentRow row : this.postCommentRepository.getWaitingPage(Page.offset(page), Page.SIZE)) {
                PostComment comment = convertToPostComment(row);
                comment.setPostTitle(row.getPostTitle());
                comment.setPostSlug(row.getPostSlug());
                comments.add(comment);
            }
            return Optional.of(new Page<>(comments, page, total));
        } catch (RepositoryException e) {
            throw new PostCommentServiceException(e);
        }
    }

    @Override
    public Optional<PostComment> approve(long commentId) throws ValidationException, PostCommentServiceException {
        ValidationUtil.isZeroOrLess(commentId);
        try {
            Optional<PostCommentRow> waiting = this.waiting(commentId);
            if (waiting.isPresent()) {
                // only pc_approved is written: a text edited meanwhile by its author is kept
                waiting.get().setApproved(true);
                this.postCommentRepository.updateApproved(waiting.get());
            }
            return waiting.map(PostCommentServiceImpl::convertToPostComment);
        } catch (RepositoryException e) {
            throw new PostCommentServiceException(e);
        }
    }

    @Override
    public Optional<PostComment> deleteWaiting(long commentId) throws ValidationException, PostCommentServiceException {
        ValidationUtil.isZeroOrLess(commentId);
        try {
            Optional<PostCommentRow> waiting = this.waiting(commentId);
            if (waiting.isPresent()) {
                this.postCommentRepository.removeById(commentId);
            }
            return waiting.map(PostCommentServiceImpl::convertToPostComment);
        } catch (RepositoryException e) {
            throw new PostCommentServiceException(e);
        }
    }

    /** The comment with this id if it waits for approval */
    private Optional<PostCommentRow> waiting(long commentId) throws PostCommentRepositoryException {
        return this.postCommentRepository.getRow(commentId).filter(row -> !row.isApproved());
    }

    @Override
    public Optional<PostComment> getById(long commentId) throws ValidationException, PostCommentServiceException {
        ValidationUtil.isZeroOrLess(commentId);
        try {
            return this.postCommentRepository.getRow(commentId).map(PostCommentServiceImpl::convertToPostComment);
        } catch (RepositoryException e) {
            throw new PostCommentServiceException(e);
        }
    }

    @Override
    public boolean update(long commentId, String text) throws ValidationException, PostCommentServiceException {
        ValidationUtil.isZeroOrLess(commentId);
        ValidationUtil.isNotBlank(text);
        try {
            Optional<PostCommentEntity> stored = this.postCommentRepository.find(commentId);
            if (!stored.isPresent()) {
                return false;
            }
            stored.get().setText(text);
            // whole seconds: MySQL would round a fraction, possibly up into the next second
            stored.get().setUpdatedAt(Timestamp.from(Instant.now().truncatedTo(ChronoUnit.SECONDS)));
            // the text and its date only: an admin's approval written meanwhile is kept
            this.postCommentRepository.updateText(stored.get());
            return true;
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

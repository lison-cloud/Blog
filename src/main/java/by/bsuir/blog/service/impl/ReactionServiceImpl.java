package by.bsuir.blog.service.impl;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.temporal.ChronoUnit;

import by.bsuir.blog.dto.Reactions;
import by.bsuir.blog.repository.ReactionRepository;
import by.bsuir.blog.repository.exception.RepositoryException;
import by.bsuir.blog.service.ReactionService;
import by.bsuir.blog.service.exception.ReactionServiceException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.service.util.ValidationUtil;

public class ReactionServiceImpl
        implements ReactionService {

    private final ReactionRepository reactionRepository;
    /** The date of a like ({@code Clock.systemUTC()} in the application, a fixed clock in tests) */
    private final Clock clock;

    public ReactionServiceImpl(ReactionRepository reactionRepository, Clock clock) {
        this.reactionRepository = reactionRepository;
        this.clock = clock;
    }

    /** Now in whole seconds, as a DATETIME holds it (MySQL would round a fraction) */
    private Timestamp now() {
        return Timestamp.from(this.clock.instant().truncatedTo(ChronoUnit.SECONDS));
    }

    @Override
    public Reactions getReactions(long postId, long viewerId) throws ValidationException, ReactionServiceException {
        ValidationUtil.isZeroOrLess(postId);
        try {
            return this.reactionRepository.getReactions(postId, Math.max(viewerId, 0));
        } catch (RepositoryException e) {
            throw new ReactionServiceException(e);
        }
    }

    @Override
    public void like(long postId, long userId) throws ValidationException, ReactionServiceException {
        ValidationUtil.isZeroOrLess(postId);
        ValidationUtil.isZeroOrLess(userId);
        try {
            this.reactionRepository.addLike(postId, userId, now());
        } catch (RepositoryException e) {
            throw new ReactionServiceException(e);
        }
    }

    @Override
    public void unlike(long postId, long userId) throws ValidationException, ReactionServiceException {
        ValidationUtil.isZeroOrLess(postId);
        ValidationUtil.isZeroOrLess(userId);
        try {
            this.reactionRepository.removeLike(postId, userId);
        } catch (RepositoryException e) {
            throw new ReactionServiceException(e);
        }
    }

    @Override
    public void save(long postId, long userId) throws ValidationException, ReactionServiceException {
        ValidationUtil.isZeroOrLess(postId);
        ValidationUtil.isZeroOrLess(userId);
        try {
            this.reactionRepository.addBookmark(postId, userId, now());
        } catch (RepositoryException e) {
            throw new ReactionServiceException(e);
        }
    }

    @Override
    public void unsave(long postId, long userId) throws ValidationException, ReactionServiceException {
        ValidationUtil.isZeroOrLess(postId);
        ValidationUtil.isZeroOrLess(userId);
        try {
            this.reactionRepository.removeBookmark(postId, userId);
        } catch (RepositoryException e) {
            throw new ReactionServiceException(e);
        }
    }
}

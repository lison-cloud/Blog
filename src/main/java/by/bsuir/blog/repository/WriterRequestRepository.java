package by.bsuir.blog.repository;

import java.util.List;
import java.util.Optional;

import by.bsuir.blog.dto.WriterRequest;
import by.bsuir.blog.entities.WriterRequestEntity;
import by.bsuir.blog.repository.exception.WriterRequestRepositoryException;

/** Requests to become a writer ({@code writer_request}, S15) */
public interface WriterRequestRepository
        extends BaseRepository<WriterRequestEntity> {

    /**
     * The newest request of the user (by date, then id); empty if they never asked. A waiting request
     * is always the newest, since a member may not ask again while one waits.
     */
    Optional<WriterRequestEntity> getLatestByUser(long userId) throws WriterRequestRepositoryException;

    /**
     * The request with this id, locking its row until the end of the transaction (SELECT ... FOR
     * UPDATE), so that two admins deciding it at once decide it once; empty if there is none
     */
    Optional<WriterRequestEntity> findForUpdate(long id) throws WriterRequestRepositoryException;

    /** How many requests wait for a decision */
    long countWaiting() throws WriterRequestRepositoryException;

    /**
     * One page of the waiting requests, oldest first, each with its member's login and the numbers of
     * their posts and comments, in one query
     */
    List<WriterRequest> getWaitingPage(long offset, int limit) throws WriterRequestRepositoryException;
}

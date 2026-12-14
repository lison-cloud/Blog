package by.bsuir.blog.service;

import java.util.Optional;

import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.WriterRequest;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.service.exception.WriterRequestRefusedException;
import by.bsuir.blog.service.exception.WriterRequestServiceException;

/**
 * Requests to become a writer (S15): a member with the role {@code user} asks with a short note, at
 * most one waiting request at a time; an admin approves it, which makes the member a writer (their
 * next request sees the new role: {@code AccountCheck}), or declines it with an optional reason, after
 * which the member may ask again.
 */
public interface WriterRequestService {

    /** The longest note, in characters ({@code wr_note}) */
    int MAX_NOTE_LENGTH = 500;

    /** The longest reason for declining ({@code wr_reason}) */
    int MAX_REASON_LENGTH = 300;

    /** The user's newest request, in whatever state; empty if they never asked */
    Optional<WriterRequest> getLatest(long userId) throws ValidationException, WriterRequestServiceException;

    /**
     * Stores a waiting request of the user with this note (trimmed), dated now, in a transaction that
     * locks the user's row, so that two requests sent at once store one.
     *
     * @throws ValidationException
     *             if the note is blank or longer than {@link #MAX_NOTE_LENGTH}
     * @throws WriterRequestRefusedException
     *             if the user is not a member with the role {@code user} (a writer, an admin, or no
     *             such user), or has a request that waits
     */
    void ask(long userId, String note) throws ValidationException, WriterRequestServiceException;

    /**
     * Page {@code page} (from 1) of the waiting requests, oldest first, each with its member's login
     * and the numbers of their posts and comments; empty if there is no such page (page 1 always
     * exists). Two queries.
     */
    Optional<Page<WriterRequest>> getWaiting(int page) throws WriterRequestServiceException;

    /**
     * Approves the waiting request with this id and makes its member a writer, in one transaction: the
     * same change of {@code user.u_ur_id} as an admin's role change, which the member's next request
     * picks up. A member who meanwhile became a writer or an admin keeps their role.
     *
     * @return the request, approved, with its member's login; empty if no request with this id waits
     *         (there is none, or it was decided already)
     */
    Optional<WriterRequest> approve(long requestId) throws ValidationException, WriterRequestServiceException;

    /**
     * Declines the waiting request with this id, with the reason (trimmed; blank for none), in one
     * transaction
     *
     * @return the request, declined, with its member's login; empty if no request with this id waits
     * @throws ValidationException
     *             if the reason is longer than {@link #MAX_REASON_LENGTH}
     */
    Optional<WriterRequest> decline(long requestId, String reason)
            throws ValidationException, WriterRequestServiceException;
}

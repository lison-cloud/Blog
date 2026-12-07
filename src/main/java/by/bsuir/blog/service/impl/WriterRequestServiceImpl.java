package by.bsuir.blog.service.impl;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.UserRole;
import by.bsuir.blog.dto.WriterRequest;
import by.bsuir.blog.entities.UserEntity;
import by.bsuir.blog.entities.WriterRequestEntity;
import by.bsuir.blog.repository.Transactions;
import by.bsuir.blog.repository.UserRepository;
import by.bsuir.blog.repository.UserRoleRepository;
import by.bsuir.blog.repository.WriterRequestRepository;
import by.bsuir.blog.repository.exception.RepositoryException;
import by.bsuir.blog.service.WriterRequestService;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.service.exception.WriterRequestRefusedException;
import by.bsuir.blog.service.exception.WriterRequestServiceException;
import by.bsuir.blog.service.util.ValidationUtil;

public class WriterRequestServiceImpl
        implements WriterRequestService {

    /** The role that may ask, and the one an approval gives ({@code user_role.ur_role}) */
    private static final String MEMBER_ROLE = "user";
    private static final String WRITER_ROLE = "writer";

    private final WriterRequestRepository writerRequestRepository;
    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final Transactions transactions;
    /** The current time, for the dates of a request and of its decision */
    private final Clock clock;

    public WriterRequestServiceImpl(WriterRequestRepository writerRequestRepository, UserRepository userRepository,
            UserRoleRepository userRoleRepository, Transactions transactions, Clock clock) {
        this.writerRequestRepository = writerRequestRepository;
        this.userRepository = userRepository;
        this.userRoleRepository = userRoleRepository;
        this.transactions = transactions;
        this.clock = clock;
    }

    /** Now, in whole seconds (MySQL would round a fraction) */
    private Timestamp now() {
        return Timestamp.from(this.clock.instant().truncatedTo(ChronoUnit.SECONDS));
    }

    @Override
    public Optional<WriterRequest> getLatest(long userId) throws ValidationException, WriterRequestServiceException {
        ValidationUtil.isZeroOrLess(userId);
        try {
            return this.writerRequestRepository.getLatestByUser(userId).map(WriterRequestServiceImpl::toRequest);
        } catch (RepositoryException e) {
            throw new WriterRequestServiceException(e);
        }
    }

    @Override
    public void ask(long userId, String note) throws ValidationException, WriterRequestServiceException {
        ValidationUtil.isZeroOrLess(userId);
        ValidationUtil.isNotBlank(note);
        String text = note.trim();
        if (text.length() > MAX_NOTE_LENGTH) {
            throw new ValidationException("the note is longer than " + MAX_NOTE_LENGTH);
        }
        Timestamp now = now();
        WriterRequestRefusedException.Reason refused;
        try {
            long memberRoleId = this.roleId(MEMBER_ROLE);
            refused = this.transactions.inTransaction(() -> {
                // a second request of the same member waits here until this one has committed
                Optional<UserEntity> user = this.userRepository.findForUpdate(userId);
                if (!user.isPresent() || user.get().getUserRoleId() != memberRoleId) {
                    return WriterRequestRefusedException.Reason.NOT_A_MEMBER;
                }
                Optional<WriterRequestEntity> latest = this.writerRequestRepository.getLatestByUser(userId);
                if (latest.isPresent() && WriterRequest.WAITING.equals(latest.get().getStatus())) {
                    return WriterRequestRefusedException.Reason.ALREADY_WAITING;
                }
                WriterRequestEntity request = new WriterRequestEntity();
                request.setUserId(userId);
                request.setNote(text);
                request.setStatus(WriterRequest.WAITING);
                request.setCreatedAt(now);
                this.writerRequestRepository.add(request);
                return null;
            });
        } catch (RepositoryException e) {
            throw new WriterRequestServiceException(e);
        }
        if (refused != null) {
            throw new WriterRequestRefusedException(refused);
        }
    }

    @Override
    public Optional<Page<WriterRequest>> getWaiting(int page) throws WriterRequestServiceException {
        try {
            long total = this.writerRequestRepository.countWaiting();
            if (!Page.exists(page, total)) {
                return Optional.empty();
            }
            return Optional.of(new Page<>(
                    this.writerRequestRepository.getWaitingPage(Page.offset(page), Page.SIZE), page, total));
        } catch (RepositoryException e) {
            throw new WriterRequestServiceException(e);
        }
    }

    @Override
    public Optional<WriterRequest> approve(long requestId) throws ValidationException, WriterRequestServiceException {
        ValidationUtil.isZeroOrLess(requestId);
        Timestamp now = now();
        try {
            long memberRoleId = this.roleId(MEMBER_ROLE);
            long writerRoleId = this.roleId(WRITER_ROLE);
            return this.transactions.inTransaction(() -> {
                Optional<WriterRequestEntity> request = this.waitingForUpdate(requestId);
                if (!request.isPresent()) {
                    return Optional.<WriterRequest>empty();
                }
                Optional<UserEntity> user = this.userRepository.findForUpdate(request.get().getUserId());
                if (user.isPresent() && user.get().getUserRoleId() == memberRoleId) {
                    // load, modify, save, as UserService.changeRole does: AccountCheck sees it next time
                    user.get().setUserRoleId(writerRoleId);
                    this.userRepository.update(user.get());
                }
                request.get().setStatus(WriterRequest.APPROVED);
                request.get().setDecidedAt(now);
                this.writerRequestRepository.update(request.get());
                return Optional.of(this.withLogin(request.get(), user));
            });
        } catch (RepositoryException e) {
            throw new WriterRequestServiceException(e);
        }
    }

    @Override
    public Optional<WriterRequest> decline(long requestId, String reason)
            throws ValidationException, WriterRequestServiceException {
        ValidationUtil.isZeroOrLess(requestId);
        String text = reason == null || reason.trim().isEmpty() ? null : reason.trim();
        if (text != null && text.length() > MAX_REASON_LENGTH) {
            throw new ValidationException("the reason is longer than " + MAX_REASON_LENGTH);
        }
        Timestamp now = now();
        try {
            return this.transactions.inTransaction(() -> {
                Optional<WriterRequestEntity> request = this.waitingForUpdate(requestId);
                if (!request.isPresent()) {
                    return Optional.<WriterRequest>empty();
                }
                request.get().setStatus(WriterRequest.DECLINED);
                request.get().setReason(text);
                request.get().setDecidedAt(now);
                this.writerRequestRepository.update(request.get());
                return Optional.of(this.withLogin(request.get(), this.userRepository.find(request.get().getUserId())));
            });
        } catch (RepositoryException e) {
            throw new WriterRequestServiceException(e);
        }
    }

    /** The request with this id, locked, if it waits */
    private Optional<WriterRequestEntity> waitingForUpdate(long requestId) throws RepositoryException {
        return this.writerRequestRepository.findForUpdate(requestId)
                .filter(request -> WriterRequest.WAITING.equals(request.getStatus()));
    }

    private WriterRequest withLogin(WriterRequestEntity entity, Optional<UserEntity> user) {
        WriterRequest request = toRequest(entity);
        user.ifPresent(u -> request.setUserLogin(u.getLogin()));
        return request;
    }

    private long roleId(String role) throws RepositoryException, WriterRequestServiceException {
        Optional<UserRole> found = this.userRoleRepository.getByRole(role);
        if (!found.isPresent()) {
            throw new WriterRequestServiceException("no role " + role);
        }
        return found.get().getId();
    }

    private static WriterRequest toRequest(WriterRequestEntity entity) {
        WriterRequest request = new WriterRequest();
        request.setId(entity.getId());
        request.setUserId(entity.getUserId());
        request.setNote(entity.getNote());
        request.setStatus(entity.getStatus());
        request.setReason(entity.getReason());
        request.setCreatedAt(entity.getCreatedAt());
        request.setDecidedAt(entity.getDecidedAt());
        return request;
    }
}

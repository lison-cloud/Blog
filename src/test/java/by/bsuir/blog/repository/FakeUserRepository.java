package by.bsuir.blog.repository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import by.bsuir.blog.dto.UserSummary;
import by.bsuir.blog.entities.AccountRow;
import by.bsuir.blog.entities.UserEntity;
import by.bsuir.blog.repository.exception.DuplicateKeyException;
import by.bsuir.blog.repository.exception.RepositoryException;
import by.bsuir.blog.repository.exception.UserRepositoryException;

/** The {@code user} table in memory */
public final class FakeUserRepository
        extends FakeBaseRepository<UserEntity>
        implements UserRepository {

    @Override
    protected long idOf(UserEntity row) {
        return row.getId();
    }

    @Override
    protected void setId(UserEntity row, long id) {
        row.setId(id);
    }

    /** Without case, as MySQL compares in the schema's collation (utf8mb4_unicode_ci) */
    @Override
    public Optional<UserEntity> getByEmail(String email) throws UserRepositoryException {
        return first(u -> u.getEmail().equalsIgnoreCase(email));
    }

    /** Like the unique keys on u_email and u_login, which compare without case */
    @Override
    public long add(UserEntity user) throws RepositoryException {
        checkEmailAndLoginFree(user);
        return super.add(user);
    }

    @Override
    public void update(UserEntity user) throws RepositoryException {
        checkEmailAndLoginFree(user);
        super.update(user);
    }

    private void checkEmailAndLoginFree(UserEntity user) throws DuplicateKeyException {
        if (first(u -> u.getId() != user.getId() && u.getEmail().equalsIgnoreCase(user.getEmail())).isPresent()) {
            throw new DuplicateKeyException("Duplicate entry '" + user.getEmail() + "' for key 'user.u_email'");
        }
        if (first(u -> u.getId() != user.getId() && u.getLogin().equalsIgnoreCase(user.getLogin())).isPresent()) {
            throw new DuplicateKeyException("Duplicate entry '" + user.getLogin() + "' for key 'user.u_login'");
        }
    }

    /** The tables getPage joins; the post and comment tables are set by the FakePostRepository built on this */
    private FakePostRepository posts;
    private FakePostCommentRepository comments;
    private FakeUserInfoRepository infos;

    void usedBy(FakePostRepository posts, FakePostCommentRepository comments) {
        this.posts = posts;
        this.comments = comments;
    }

    /** The user_info table, for the registration dates of getPage; without it they are null */
    public FakeUserRepository withInfos(FakeUserInfoRepository infos) {
        this.infos = infos;
        return this;
    }

    /** The fake has no locks: tests run on one thread */
    @Override
    public long countByRoleForUpdate(long roleId) throws UserRepositoryException {
        return where(u -> u.getUserRoleId() == roleId).size();
    }

    /** The fake has no locks: tests run on one thread */
    @Override
    public Optional<UserEntity> findForUpdate(long id) throws UserRepositoryException {
        return first(u -> u.getId() == id);
    }

    @Override
    public long count() throws UserRepositoryException {
        return rows().size();
    }

    /** In id order, with the role name, the registration date and the counts the subqueries give */
    @Override
    public List<UserSummary> getPage(long offset, int limit) throws UserRepositoryException {
        List<UserSummary> page = new ArrayList<>();
        for (UserEntity user : rows().stream().skip(offset).limit(limit).collect(Collectors.toList())) {
            UserSummary summary = new UserSummary();
            summary.setId(user.getId());
            summary.setLogin(user.getLogin());
            summary.setEmail(user.getEmail());
            summary.setRole(ROLES.get(user.getUserRoleId()));
            if (this.infos != null && user.getUserInfoId() != null) {
                this.infos.rows().stream().filter(i -> i.getId() == user.getUserInfoId()).findFirst()
                        .ifPresent(i -> summary.setRegisteredAt(i.getRegisteredAt()));
            }
            summary.setPosts(this.posts == null ? 0
                    : this.posts.rows().stream().filter(p -> p.getUserId() == user.getId()).count());
            summary.setComments(this.comments == null ? 0
                    : this.comments.rows().stream().filter(c -> c.getUserId() == user.getId()).count());
            page.add(summary);
        }
        return page;
    }

    /** Joins the role names of {@link FakeUserRoleRepository}'s three seeded roles */
    @Override
    public Optional<AccountRow> getAccount(long id) throws UserRepositoryException {
        return first(u -> u.getId() == id).map(u -> {
            AccountRow row = new AccountRow();
            row.setId(u.getId());
            row.setLogin(u.getLogin());
            row.setPasswordHash(u.getPasswordHash());
            row.setRole(ROLES.get(u.getUserRoleId()));
            return row;
        });
    }

    private static final Map<Long, String> ROLES = new HashMap<>();

    static {
        ROLES.put(FakeUserRoleRepository.ADMIN, "admin");
        ROLES.put(FakeUserRoleRepository.WRITER, "writer");
        ROLES.put(FakeUserRoleRepository.USER, "user");
    }

    /** Without case, as MySQL compares */
    @Override
    public Optional<UserEntity> getByLogin(String login) throws UserRepositoryException {
        return first(u -> u.getLogin().equalsIgnoreCase(login));
    }

}

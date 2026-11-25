package by.bsuir.blog.repository;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import by.bsuir.blog.entities.AccountRow;
import by.bsuir.blog.entities.UserEntity;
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

    @Override
    public Optional<UserEntity> getByEmail(String email) throws UserRepositoryException {
        return first(u -> u.getEmail().equals(email));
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

    @Override
    public Optional<UserEntity> getByLogin(String login) throws UserRepositoryException {
        return first(u -> u.getLogin().equals(login));
    }

}

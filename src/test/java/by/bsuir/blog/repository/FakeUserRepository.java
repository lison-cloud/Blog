package by.bsuir.blog.repository;

import java.util.Optional;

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

    @Override
    public Optional<UserEntity> getByLogin(String login) throws UserRepositoryException {
        return first(u -> u.getLogin().equals(login));
    }

}

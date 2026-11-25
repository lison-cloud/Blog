package by.bsuir.blog.repository;

import java.util.Optional;

import by.bsuir.blog.entities.AccountRow;
import by.bsuir.blog.entities.UserEntity;
import by.bsuir.blog.repository.exception.UserRepositoryException;

public interface UserRepository
        extends BaseRepository<UserEntity> {

    Optional<UserEntity> getByEmail(String email) throws UserRepositoryException;

    Optional<UserEntity> getByLogin(String login) throws UserRepositoryException;

    /** The user's id, login, password hash and role name in one query; empty if there is no such user */
    Optional<AccountRow> getAccount(long id) throws UserRepositoryException;

}

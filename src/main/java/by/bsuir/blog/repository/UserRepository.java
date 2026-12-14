package by.bsuir.blog.repository;

import java.util.List;
import java.util.Optional;

import by.bsuir.blog.dto.UserSummary;
import by.bsuir.blog.entities.AccountRow;
import by.bsuir.blog.entities.UserEntity;
import by.bsuir.blog.repository.exception.UserRepositoryException;

public interface UserRepository
        extends BaseRepository<UserEntity> {

    Optional<UserEntity> getByEmail(String email) throws UserRepositoryException;

    Optional<UserEntity> getByLogin(String login) throws UserRepositoryException;

    /** The user's id, login, password hash and role name in one query; empty if there is no such user */
    Optional<AccountRow> getAccount(long id) throws UserRepositoryException;

    /**
     * How many users have the role, locking their rows until the end of the transaction (SELECT ...
     * FOR UPDATE): a concurrent transaction that counts them the same way waits until this one ends,
     * and then sees what it changed. Outside a transaction the lock ends with the statement.
     */
    long countByRoleForUpdate(long roleId) throws UserRepositoryException;

    /**
     * The user with this id, locking their row until the end of the transaction (SELECT ... FOR
     * UPDATE): what serialises the requests of one member to become a writer; empty if there is none
     */
    Optional<UserEntity> findForUpdate(long id) throws UserRepositoryException;

    /** How many users there are */
    long count() throws UserRepositoryException;

    /**
     * One page of the users, in id order (the order they signed up), each with their role, registration
     * date and the numbers of their posts and comments, in one query
     */
    List<UserSummary> getPage(long offset, int limit) throws UserRepositoryException;

}

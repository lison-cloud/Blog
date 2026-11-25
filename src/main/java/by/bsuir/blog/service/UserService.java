package by.bsuir.blog.service;

import java.util.Optional;

import by.bsuir.blog.dto.Account;
import by.bsuir.blog.dto.User;
import by.bsuir.blog.service.exception.EmailTakenException;
import by.bsuir.blog.service.exception.LoginTakenException;
import by.bsuir.blog.service.exception.UserServiceException;
import by.bsuir.blog.service.exception.ValidationException;

public interface UserService {

    Optional<User> authenticate(String email, String passwd) throws ValidationException, UserServiceException;

    Optional<User> getByEmail(String userEmail) throws ValidationException, UserServiceException;

    Optional<User> getByLogin(String userLogin) throws ValidationException, UserServiceException;

    /**
     * The account of the user with this id as a session keeps it (id, login, role and a stamp of the
     * password, see {@link Account}), read in one query; empty if there is no such user. The
     * controller compares it with the session on every request of a logged-in user.
     */
    Optional<Account> getAccount(long userId) throws UserServiceException;

    /**
     * Creates an account with the role "user". The returned user, like every {@link User}, does not
     * carry the password hash.
     *
     * @throws EmailTakenException
     *             if another account uses the email
     * @throws LoginTakenException
     *             if another account uses the login
     * @throws ValidationException
     *             if the email, login or password is not valid
     */
    User register(String email, String login, String passwd) throws ValidationException, UserServiceException;

    /** Replaces the password hash of the stored user with one of {@code newPasswd}; nothing else changes */
    void changePassword(User user, String newPasswd) throws ValidationException, UserServiceException;

    /**
     * Changes the stored user with the id of {@code user}: email, login, role, and the name and surname
     * of their profile. The password hash and the registration date are kept.
     *
     * @throws EmailTakenException
     *             if another account uses the email
     * @throws LoginTakenException
     *             if another account uses the login
     */
    void update(User user) throws ValidationException, UserServiceException;

    /**
     * Deletes the user with the id of {@code user} and their profile row.
     *
     * @throws by.bsuir.blog.service.exception.UserHasContentException
     *             if the user has written posts or comments; nothing is deleted then
     */
    void delete(User user) throws ValidationException, UserServiceException;
}

package by.bsuir.blog.service;

import java.util.Optional;

import by.bsuir.blog.dto.Account;
import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.User;
import by.bsuir.blog.dto.UserSummary;
import by.bsuir.blog.service.exception.EmailTakenException;
import by.bsuir.blog.service.exception.LoginTakenException;
import by.bsuir.blog.service.exception.RoleChangeRefusedException;
import by.bsuir.blog.service.exception.UserServiceException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.service.exception.WrongPasswordException;

public interface UserService {

    Optional<User> authenticate(String email, String passwd) throws ValidationException, UserServiceException;

    Optional<User> getByLogin(String userLogin) throws ValidationException, UserServiceException;

    /**
     * The account of the user with this id as a session keeps it (id, login, role and a stamp of the
     * password, see {@link Account}), read in one query; empty if there is no such user. The
     * controller compares it with the session on every request of a logged-in user.
     */
    Optional<Account> getAccount(long userId) throws UserServiceException;

    /**
     * Page {@code page} (from 1) of every user, in the order they signed up, with their role,
     * registration date and numbers of posts and comments, for the admin's list; in two queries.
     * Empty if there is no such page.
     */
    Optional<Page<UserSummary>> getPage(int page) throws UserServiceException;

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
     * Sets the name, surname and bio of the user's profile (creating their user_info row if they have
     * none); a blank value is stored as none, and the bio's line breaks are stored as {@code \n}.
     * Nothing else changes.
     *
     * @throws ValidationException
     *             if the name or surname is longer than 50 characters or contains a control character,
     *             or the bio is longer than 500 or contains a control character but a line break
     * @throws UserServiceException
     *             also if there is no user with the id
     */
    void updateProfile(long userId, String name, String surname, String bio) throws ValidationException, UserServiceException;

    /**
     * Changes the user's email and login, after checking their current password. Nothing else
     * changes: posts and comments refer to their author by id and show the new login at once.
     *
     * @throws WrongPasswordException
     *             if {@code currentPasswd} is not the user's password; nothing changes then
     * @throws EmailTakenException
     *             if another account uses the email
     * @throws LoginTakenException
     *             if another account uses the login
     * @throws ValidationException
     *             if the email or login is not valid
     */
    void changeAccount(long userId, String currentPasswd, String email, String login)
            throws ValidationException, UserServiceException;

    /**
     * Sets a new password after checking the current one, with the rules of sign-up for the new one.
     * Every session opened with the old password ends at its next request (the caller logs the
     * current session in again).
     *
     * @throws WrongPasswordException
     *             if {@code currentPasswd} is not the user's password; nothing changes then
     * @throws ValidationException
     *             if the new password is not valid
     */
    void changePassword(long userId, String currentPasswd, String newPasswd)
            throws ValidationException, UserServiceException;

    /**
     * Gives the user another role ("user", "writer" or "admin"), as the admin with id {@code adminId}
     * asks. Two safeguards: an admin cannot take their own admin role away, and the last admin cannot
     * lose theirs. The check and the change run in one transaction that locks the admins' rows, so two
     * admins demoting each other at the same moment cannot both succeed. The user's sessions see the
     * new role on their next request.
     *
     * @return the user's login; empty, and nothing changed, if there is no user with the id
     * @throws RoleChangeRefusedException
     *             if a safeguard refuses the change
     * @throws ValidationException
     *             if the role is not one of the roles
     */
    Optional<String> changeRole(long adminId, long userId, String role) throws ValidationException, UserServiceException;

    /**
     * Deletes the user with the id of {@code user} and their profile row.
     *
     * @throws by.bsuir.blog.service.exception.UserHasContentException
     *             if the user has written posts or comments; nothing is deleted then
     */
    void delete(User user) throws ValidationException, UserServiceException;
}

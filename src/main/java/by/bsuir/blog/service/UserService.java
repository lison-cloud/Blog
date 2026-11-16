package by.bsuir.blog.service;

import java.util.Optional;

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
     * @throws EmailTakenException
     *             if another account uses the user's email
     * @throws LoginTakenException
     *             if another account uses the user's login
     */
    void save(User user) throws ValidationException, UserServiceException;

    /**
     * Creates an account with the role "user".
     *
     * @throws EmailTakenException
     *             if another account uses the email
     * @throws LoginTakenException
     *             if another account uses the login
     * @throws ValidationException
     *             if the email, login or password is not valid
     */
    User register(String email, String login, String passwd) throws ValidationException, UserServiceException;

    void changePassword(User user, String newPasswd) throws ValidationException, UserServiceException;

    void update(User user) throws ValidationException, UserServiceException;

    void delete(User id) throws ValidationException, UserServiceException;
}

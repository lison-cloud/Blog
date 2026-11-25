package by.bsuir.blog.service.impl;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import by.bsuir.blog.dto.User;
import by.bsuir.blog.dto.UserInfo;
import by.bsuir.blog.dto.UserRole;
import by.bsuir.blog.entities.UserEntity;
import by.bsuir.blog.repository.UserRepository;
import by.bsuir.blog.repository.UserRoleRepository;
import by.bsuir.blog.repository.exception.RepositoryException;
import by.bsuir.blog.repository.exception.UserRepositoryException;
import by.bsuir.blog.repository.exception.UserRoleRepositoryException;
import by.bsuir.blog.service.UserInfoService;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.exception.EmailTakenException;
import by.bsuir.blog.service.exception.LoginTakenException;
import by.bsuir.blog.service.exception.UserInfoServiceException;
import by.bsuir.blog.service.exception.UserServiceException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.service.util.AuthenticationUtil;
import by.bsuir.blog.service.util.ValidationUtil;

/**
 * The password hash stays inside this class: it is read and written on {@link UserEntity} only,
 * and the {@link User} objects handed to the actions and views do not carry it.
 */
public class UserServiceImpl
        implements UserService {

    private static final Logger LOGGER = LogManager.getLogger(UserServiceImpl.class);

    private static final String NEW_USER_ROLE = "user";

    private final AuthenticationUtil authenticationUtil;

    private final UserInfoService userInfoService;

    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;

    public UserServiceImpl(UserRepository userRepository, UserRoleRepository userRoleRepository,
            UserInfoService userInfoService, AuthenticationUtil authenticationUtil) {
        this.userRepository = userRepository;
        this.userRoleRepository = userRoleRepository;
        this.userInfoService = userInfoService;
        this.authenticationUtil = authenticationUtil;
    }

    @Override
    public Optional<User> authenticate(String email, String passwd) throws ValidationException, UserServiceException {
        ValidationUtil.isValidEmail(email);
        ValidationUtil.isValidPassword(passwd);

        Optional<UserEntity> entity;
        try {
            entity = this.userRepository.getByEmail(email);
        } catch (UserRepositoryException e) {
            throw new UserServiceException(e);
        }

        if (!entity.isPresent() || !this.authenticationUtil.authenticate(entity.get(), passwd)) {
            // no email or login: the log must not record who tried, or which addresses have accounts
            LOGGER.warn("Failed log-in: unknown email or wrong password");
            return Optional.empty();
        }

        return Optional.of(this.convertToUser(entity.get()));
    }

    @Override
    public User register(String email, String login, String passwd)
            throws ValidationException, UserServiceException {
        ValidationUtil.isValidEmail(email);
        ValidationUtil.isValidLogin(login);
        ValidationUtil.isValidPassword(passwd);

        this.checkEmailAndLoginFree(email, login);

        UserEntity entity = new UserEntity();
        entity.setEmail(email);
        entity.setLogin(login);
        entity.setPasswordHash(
                this.authenticationUtil.createNewPassword(passwd));
        entity.setUserRoleId(this.roleId(NEW_USER_ROLE));

        UserInfo userInfo = new UserInfo();
        userInfo.setRegisteredAt(new Timestamp(Instant.now().toEpochMilli()));

        try {
            userInfo.setId(this.userInfoService.save(userInfo));
            entity.setUserInfoId(userInfo.getId());
            entity.setId(this.userRepository.add(entity));
        } catch (UserInfoServiceException | RepositoryException e) {
            throw new UserServiceException(e);
        }

        User user = new User();
        user.setId(entity.getId());
        user.setEmail(email);
        user.setLogin(login);
        user.setUserInfo(userInfo);
        user.setUserRole(NEW_USER_ROLE);
        return user;
    }

    @Override
    public Optional<User> getByLogin(String userLogin) throws ValidationException, UserServiceException {
        ValidationUtil.isValidLogin(userLogin);

        Optional<UserEntity> entity;
        try {
            entity = this.userRepository.getByLogin(userLogin);
        } catch (UserRepositoryException e) {
            throw new UserServiceException(e);
        }
        if (!entity.isPresent())
            return Optional.empty();
        return Optional.of(this.convertToUser(entity.get()));
    }

    /** The view of a user: everything but the password hash */
    private User convertToUser(UserEntity entity) throws UserServiceException {
        User user = new User();
        user.setId(entity.getId());
        user.setEmail(entity.getEmail());
        user.setLogin(entity.getLogin());

        // u_ui_id is nullable: a user without a user_info row has no name and no registration date
        UserInfo userInfo = null;
        if (entity.getUserInfoId() != null) {
            try {
                userInfo = this.userInfoService.get(entity.getUserInfoId()).orElseThrow(UserServiceException::new);
            } catch (UserInfoServiceException | ValidationException e) {
                throw new UserServiceException("No user_info row for user id " + user.getId(), e);
            }
        }

        user.setUserInfo(userInfo);

        UserRole role = null;
        try {
            role = this.userRoleRepository.find(entity.getUserRoleId()).orElseThrow(UserServiceException::new);
        } catch (RepositoryException e) {
            throw new UserServiceException("No role for user id " + user.getId(), e);
        }

        user.setUserRole(role.getRole());
        return user;
    }

    private long roleId(String role) throws UserServiceException {
        try {
            return this.userRoleRepository.getByRole(role).orElseThrow(UserServiceException::new).getId();
        } catch (UserRoleRepositoryException e) {
            throw new UserServiceException(e);
        }
    }

    /** The stored row of an existing user, password hash included */
    private UserEntity loadEntity(User user) throws UserServiceException {
        try {
            return this.userRepository.find(user.getId())
                    .orElseThrow(() -> new UserServiceException("no user with id " + user.getId()));
        } catch (RepositoryException e) {
            throw new UserServiceException(e);
        }
    }

    private void checkEmailAndLoginFree(String email, String login)
            throws EmailTakenException, LoginTakenException, UserServiceException {
        try {
            if (this.userRepository.getByEmail(email).isPresent())
                throw new EmailTakenException("email is taken");
            if (this.userRepository.getByLogin(login).isPresent())
                throw new LoginTakenException("login is taken");
        } catch (UserRepositoryException e) {
            throw new UserServiceException(e);
        }
    }

    /** Changes the user's email, login, role and user_info row; the password hash is kept */
    @Override
    public void update(User user) throws ValidationException, UserServiceException {
        ValidationUtil.isPresented(user);

        UserEntity entity = this.loadEntity(user);
        entity.setEmail(user.getEmail());
        entity.setLogin(user.getLogin());
        entity.setUserRoleId(this.roleId(user.getUserRole()));
        try {
            this.userInfoService.update(user.getUserInfo());
            this.userRepository.update(entity);
        } catch (UserInfoServiceException | RepositoryException e) {
            throw new UserServiceException(e);
        }
    }

    @Override
    public void delete(User user) throws ValidationException, UserServiceException {
        ValidationUtil.isPresented(user);

        try {
            this.userRepository.removeById(user.getId());
            if (user.getUserInfo() != null) {
                this.userInfoService.delete(user.getUserInfo().getId());
            }
        } catch (RepositoryException | UserInfoServiceException e) {
            throw new UserServiceException(e);
        }
    }

    @Override
    public Optional<User> getByEmail(String userEmail) throws ValidationException, UserServiceException {
        ValidationUtil.isValidEmail(userEmail);

        Optional<UserEntity> entity;
        try {
            entity = this.userRepository.getByEmail(userEmail);
        } catch (UserRepositoryException e) {
            throw new UserServiceException(e);
        }
        if (!entity.isPresent())
            return Optional.empty();
        return Optional.of(this.convertToUser(entity.get()));
    }

    @Override
    public void changePassword(User user, String newPasswd) throws ValidationException, UserServiceException {
        ValidationUtil.isPresented(user);
        ValidationUtil.isValidPassword(newPasswd);

        UserEntity entity = this.loadEntity(user);
        entity.setPasswordHash(
                this.authenticationUtil.createNewPassword(newPasswd));
        try {
            this.userRepository.update(entity);
        } catch (RepositoryException e) {
            throw new UserServiceException(e);
        }
    }

}

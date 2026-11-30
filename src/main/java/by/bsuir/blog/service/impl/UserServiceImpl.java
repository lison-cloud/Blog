package by.bsuir.blog.service.impl;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import by.bsuir.blog.dto.Account;
import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.User;
import by.bsuir.blog.dto.UserInfo;
import by.bsuir.blog.dto.UserRole;
import by.bsuir.blog.dto.UserSummary;
import by.bsuir.blog.entities.UserEntity;
import by.bsuir.blog.repository.PostCommentRepository;
import by.bsuir.blog.repository.PostRepository;
import by.bsuir.blog.repository.Transactions;
import by.bsuir.blog.repository.UserInfoRepository;
import by.bsuir.blog.repository.UserRepository;
import by.bsuir.blog.repository.UserRoleRepository;
import by.bsuir.blog.repository.exception.DuplicateKeyException;
import by.bsuir.blog.repository.exception.RepositoryException;
import by.bsuir.blog.repository.exception.UserRepositoryException;
import by.bsuir.blog.repository.exception.UserRoleRepositoryException;
import by.bsuir.blog.service.UserService;
import by.bsuir.blog.service.exception.EmailTakenException;
import by.bsuir.blog.service.exception.LoginTakenException;
import by.bsuir.blog.service.exception.RoleChangeRefusedException;
import by.bsuir.blog.service.exception.UserHasContentException;
import by.bsuir.blog.service.exception.UserServiceException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.service.exception.WrongPasswordException;
import by.bsuir.blog.service.util.AuthenticationUtil;
import by.bsuir.blog.service.util.ValidationUtil;

/**
 * The password hash stays inside this class: it is read and written on {@link UserEntity} only,
 * and the {@link User} objects handed to the actions and views do not carry it.
 * <p>
 * A user is two rows, {@code user} and its {@code user_info}; every method that writes both does so
 * in one transaction.
 */
public class UserServiceImpl
        implements UserService {

    private static final Logger LOGGER = LogManager.getLogger(UserServiceImpl.class);

    private static final String NEW_USER_ROLE = "user";
    private static final String ADMIN_ROLE = "admin";

    private final AuthenticationUtil authenticationUtil;

    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final UserInfoRepository userInfoRepository;
    private final PostRepository postRepository;
    private final PostCommentRepository postCommentRepository;
    private final Transactions transactions;

    public UserServiceImpl(UserRepository userRepository, UserRoleRepository userRoleRepository,
            UserInfoRepository userInfoRepository, PostRepository postRepository,
            PostCommentRepository postCommentRepository, AuthenticationUtil authenticationUtil,
            Transactions transactions) {
        this.userRepository = userRepository;
        this.userRoleRepository = userRoleRepository;
        this.userInfoRepository = userInfoRepository;
        this.postRepository = postRepository;
        this.postCommentRepository = postCommentRepository;
        this.authenticationUtil = authenticationUtil;
        this.transactions = transactions;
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

    /** The user_info row and the user row are written in one transaction: both or neither */
    @Override
    public User register(String email, String login, String passwd)
            throws ValidationException, UserServiceException {
        ValidationUtil.isValidEmail(email);
        ValidationUtil.isValidLogin(login);
        ValidationUtil.isValidPassword(passwd);

        this.checkEmailAndLoginFree(email, login, 0);

        UserEntity entity = new UserEntity();
        entity.setEmail(email);
        entity.setLogin(login);
        entity.setPasswordHash(
                this.authenticationUtil.createNewPassword(passwd));
        entity.setUserRoleId(this.roleId(NEW_USER_ROLE));

        UserInfo userInfo = new UserInfo();
        userInfo.setRegisteredAt(new Timestamp(Instant.now().toEpochMilli()));

        try {
            this.transactions.inTransaction(() -> {
                userInfo.setId(this.userInfoRepository.add(userInfo));
                entity.setUserInfoId(userInfo.getId());
                entity.setId(this.userRepository.add(entity));
                return null;
            });
        } catch (DuplicateKeyException e) {
            // another sign-up took the email or login since the check above: say which
            this.checkEmailAndLoginFree(email, login, 0);
            throw new UserServiceException(e);
        } catch (RepositoryException e) {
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

    @Override
    public Optional<Account> getAccount(long userId) throws UserServiceException {
        try {
            return this.userRepository.getAccount(userId).map(row -> new Account(row.getId(), row.getLogin(),
                    row.getRole(), passwordStamp(row.getPasswordHash())));
        } catch (UserRepositoryException e) {
            throw new UserServiceException(e);
        }
    }

    @Override
    public Optional<Page<UserSummary>> getPage(int page) throws UserServiceException {
        if (page < 1) {
            return Optional.empty();
        }
        try {
            long total = this.userRepository.count();
            if (!Page.exists(page, total)) {
                return Optional.empty();
            }
            return Optional.of(new Page<>(this.userRepository.getPage(Page.offset(page), Page.SIZE), page, total));
        } catch (UserRepositoryException e) {
            throw new UserServiceException(e);
        }
    }

    @Override
    public Optional<String> changeRole(long adminId, long userId, String role)
            throws ValidationException, UserServiceException {
        ValidationUtil.isZeroOrLess(userId);
        ValidationUtil.isPresented(role);
        long newRoleId;
        long adminRoleId;
        try {
            Optional<UserRole> found = this.userRoleRepository.getByRole(role);
            if (!found.isPresent()) {
                throw new ValidationException("no role " + role);
            }
            newRoleId = found.get().getId();
            adminRoleId = this.roleId(ADMIN_ROLE);
        } catch (UserRoleRepositoryException e) {
            throw new UserServiceException(e);
        }
        if (adminId == userId && newRoleId != adminRoleId) {
            throw new RoleChangeRefusedException(RoleChangeRefusedException.Reason.OWN_ROLE);
        }

        // what the transaction found: the user's login, if there is such a user
        String[] login = new String[1];
        RoleChange outcome;
        try {
            outcome = this.transactions.inTransaction(() -> {
                // lock the admins first: a concurrent demotion waits here, and then counts what this one left
                long admins = this.userRepository.countByRoleForUpdate(adminRoleId);
                Optional<UserEntity> user = this.userRepository.find(userId);
                if (!user.isPresent()) {
                    return RoleChange.NO_USER;
                }
                login[0] = user.get().getLogin();
                if (user.get().getUserRoleId() == adminRoleId && newRoleId != adminRoleId && admins <= 1) {
                    return RoleChange.LAST_ADMIN;
                }
                user.get().setUserRoleId(newRoleId);
                this.userRepository.update(user.get());
                return RoleChange.CHANGED;
            });
        } catch (RepositoryException e) {
            throw new UserServiceException(e);
        }
        if (outcome == RoleChange.LAST_ADMIN) {
            throw new RoleChangeRefusedException(RoleChangeRefusedException.Reason.LAST_ADMIN);
        }
        return Optional.ofNullable(login[0]);
    }

    /** What the transaction of {@link #changeRole} did */
    private enum RoleChange {
        CHANGED, NO_USER, LAST_ADMIN
    }

    /**
     * A digest of the stored password hash (the first 16 bytes of its SHA-256, in hex): it changes
     * whenever the hash does, which is every time a password is set, since bcrypt salts each hash
     * anew; and it is no help for guessing the password, because it does not contain the salt
     */
    static String passwordStamp(String passwordHash) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(passwordHash.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < 16; i++) {
                hex.append(String.format("%02x", digest[i]));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("every Java platform has SHA-256", e);
        }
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
                userInfo = this.userInfoRepository.find(entity.getUserInfoId())
                        .orElseThrow(() -> new UserServiceException("No user_info row for user id " + user.getId()));
            } catch (RepositoryException e) {
                throw new UserServiceException(e);
            }
        }

        user.setUserInfo(userInfo);

        UserRole role = null;
        try {
            role = this.userRoleRepository.find(entity.getUserRoleId())
                    .orElseThrow(() -> new UserServiceException("No role for user id " + user.getId()));
        } catch (RepositoryException e) {
            throw new UserServiceException(e);
        }

        user.setUserRole(role.getRole());
        return user;
    }

    private long roleId(String role) throws UserServiceException {
        try {
            return this.userRoleRepository.getByRole(role)
                    .orElseThrow(() -> new UserServiceException("no role " + role)).getId();
        } catch (UserRoleRepositoryException e) {
            throw new UserServiceException(e);
        }
    }

    /** The stored row of an existing user, password hash included */
    private UserEntity loadEntity(User user) throws UserServiceException {
        return this.loadEntity(user.getId());
    }

    /** The stored row of an existing user, password hash included */
    private UserEntity loadEntity(long userId) throws UserServiceException {
        try {
            return this.userRepository.find(userId)
                    .orElseThrow(() -> new UserServiceException("no user with id " + userId));
        } catch (RepositoryException e) {
            throw new UserServiceException(e);
        }
    }

    /** Throws if another account than {@code ownId} (0 for none) uses the email or the login */
    private void checkEmailAndLoginFree(String email, String login, long ownId)
            throws EmailTakenException, LoginTakenException, UserServiceException {
        try {
            Optional<UserEntity> byEmail = this.userRepository.getByEmail(email);
            if (byEmail.isPresent() && byEmail.get().getId() != ownId)
                throw new EmailTakenException("email is taken");
            Optional<UserEntity> byLogin = this.userRepository.getByLogin(login);
            if (byLogin.isPresent() && byLogin.get().getId() != ownId)
                throw new LoginTakenException("login is taken");
        } catch (UserRepositoryException e) {
            throw new UserServiceException(e);
        }
    }

    /**
     * Changes the user's email, login and role, and the name and surname of their user_info row
     * (creating the row if they have none); the password hash and the registration date are kept.
     * A changed login is also changed on the user's comments, which name their author by login. All
     * of it in one transaction.
     */
    @Override
    public void update(User user) throws ValidationException, UserServiceException {
        ValidationUtil.isPresented(user);
        ValidationUtil.isValidEmail(user.getEmail());
        ValidationUtil.isValidLogin(user.getLogin());
        ValidationUtil.isPresented(user.getUserRole());
        this.checkEmailAndLoginFree(user.getEmail(), user.getLogin(), user.getId());

        UserEntity entity = this.loadEntity(user);
        String oldLogin = entity.getLogin();
        entity.setEmail(user.getEmail());
        entity.setLogin(user.getLogin());
        entity.setUserRoleId(this.roleId(user.getUserRole()));
        UserInfo given = user.getUserInfo();
        try {
            this.transactions.inTransaction(() -> {
                if (given != null) {
                    this.saveInfo(entity, given);
                }
                this.userRepository.update(entity);
                if (!oldLogin.equals(entity.getLogin())) {
                    this.postCommentRepository.updateUserLogin(oldLogin, entity.getLogin());
                }
                return null;
            });
        } catch (DuplicateKeyException e) {
            this.checkEmailAndLoginFree(user.getEmail(), user.getLogin(), user.getId());
            throw new UserServiceException(e);
        } catch (RepositoryException e) {
            throw new UserServiceException(e);
        }
    }

    @Override
    public void updateProfile(long userId, String name, String surname)
            throws ValidationException, UserServiceException {
        ValidationUtil.isZeroOrLess(userId);
        UserInfo given = new UserInfo();
        given.setName(blankToNull(name));
        given.setSurname(blankToNull(surname));
        ValidationUtil.isValidName(given.getName());
        ValidationUtil.isValidName(given.getSurname());

        UserEntity entity = this.loadEntity(userId);
        Long infoId = entity.getUserInfoId();
        try {
            this.transactions.inTransaction(() -> {
                this.saveInfo(entity, given);
                if (!Objects.equals(entity.getUserInfoId(), infoId)) {
                    // a new user_info row: the user row must point to it
                    this.userRepository.update(entity);
                }
                return null;
            });
        } catch (RepositoryException e) {
            throw new UserServiceException(e);
        }
    }

    /** The text trimmed, or null if it is null or blank */
    private static String blankToNull(String text) {
        return text == null || text.trim().isEmpty() ? null : text.trim();
    }

    @Override
    public void changeAccount(long userId, String currentPasswd, String email, String login)
            throws ValidationException, UserServiceException {
        ValidationUtil.isZeroOrLess(userId);
        ValidationUtil.isValidEmail(email);
        ValidationUtil.isValidLogin(login);
        UserEntity entity = this.loadEntity(userId);
        this.checkPassword(entity, currentPasswd);
        this.checkEmailAndLoginFree(email, login, userId);

        String oldLogin = entity.getLogin();
        entity.setEmail(email);
        entity.setLogin(login);
        try {
            this.transactions.inTransaction(() -> {
                this.userRepository.update(entity);
                if (!oldLogin.equals(login)) {
                    // comments name their author by login
                    this.postCommentRepository.updateUserLogin(oldLogin, login);
                }
                return null;
            });
        } catch (DuplicateKeyException e) {
            this.checkEmailAndLoginFree(email, login, userId);
            throw new UserServiceException(e);
        } catch (RepositoryException e) {
            throw new UserServiceException(e);
        }
    }

    @Override
    public void changePassword(long userId, String currentPasswd, String newPasswd)
            throws ValidationException, UserServiceException {
        ValidationUtil.isZeroOrLess(userId);
        ValidationUtil.isValidPassword(newPasswd);
        UserEntity entity = this.loadEntity(userId);
        this.checkPassword(entity, currentPasswd);

        entity.setPasswordHash(this.authenticationUtil.createNewPassword(newPasswd));
        try {
            this.userRepository.update(entity);
        } catch (RepositoryException e) {
            throw new UserServiceException(e);
        }
    }

    /** Throws unless {@code passwd} is the stored user's password */
    private void checkPassword(UserEntity entity, String passwd) throws WrongPasswordException {
        if (passwd == null || passwd.isEmpty() || !this.authenticationUtil.authenticate(entity, passwd)) {
            // the id only: a login or email would identify a person
            LOGGER.warn("Wrong current password given to change the account of user id {}", entity.getId());
            throw new WrongPasswordException("wrong current password");
        }
    }

    /** Writes the name and surname to the user's own user_info row; the id in {@code given} is ignored */
    private void saveInfo(UserEntity entity, UserInfo given) throws RepositoryException {
        Optional<UserInfo> stored = entity.getUserInfoId() == null ? Optional.empty()
                : this.userInfoRepository.find(entity.getUserInfoId());
        if (stored.isPresent()) {
            stored.get().setName(given.getName());
            stored.get().setSurname(given.getSurname());
            this.userInfoRepository.update(stored.get());
        } else {
            UserInfo info = new UserInfo();
            info.setName(given.getName());
            info.setSurname(given.getSurname());
            info.setRegisteredAt(new Timestamp(Instant.now().toEpochMilli()));
            entity.setUserInfoId(this.userInfoRepository.add(info));
        }
    }

    /**
     * Deletes the user and their user_info row, in one transaction. A user who has written posts or
     * comments is not deleted: deleting their posts would also delete other users' comments on them,
     * and keeping them would leave content without an author. Their content must be deleted (or, once
     * that exists, moved to another author) first.
     *
     * @throws UserHasContentException if the user has posts or comments
     */
    @Override
    public void delete(User user) throws ValidationException, UserServiceException {
        ValidationUtil.isPresented(user);

        UserEntity entity = this.loadEntity(user);
        boolean deleted;
        try {
            deleted = this.transactions.inTransaction(() -> {
                if (!this.postRepository.getByUserId(entity.getId()).isEmpty()
                        || !this.postCommentRepository.getByUserLogin(entity.getLogin()).isEmpty()) {
                    return false;
                }
                // user refers to user_info, so the user row goes first
                this.userRepository.removeById(entity.getId());
                if (entity.getUserInfoId() != null) {
                    this.userInfoRepository.removeById(entity.getUserInfoId());
                }
                return true;
            });
        } catch (RepositoryException e) {
            throw new UserServiceException(e);
        }
        if (!deleted) {
            throw new UserHasContentException("user " + entity.getId() + " has posts or comments");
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
            // load, modify, save: every other column keeps the value just read
            this.userRepository.update(entity);
        } catch (RepositoryException e) {
            throw new UserServiceException(e);
        }
    }

}

package by.bsuir.blog.service.util.impl;

import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.mindrot.jbcrypt.BCrypt;

import by.bsuir.blog.entities.UserEntity;
import by.bsuir.blog.service.util.AuthenticationUtil;

public class AuthenticationUtilImpl
        implements AuthenticationUtil {

    private static final Logger LOGGER = LogManager.getLogger(AuthenticationUtilImpl.class);

    private static final SecureRandom RANDOM;
    private static final int HASHING_ROUNDS = 10;

    static {
        try {
            RANDOM = SecureRandom.getInstanceStrong();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("No such algorithm", e);
        }
    }

    @Override
    public boolean authenticate(UserEntity entity, String passwd) {
        String hash = entity.getHashPassword();
        if (passwd == null || hash == null) {
            return false;
        }
        try {
            return BCrypt.checkpw(passwd, hash);
        } catch (IllegalArgumentException | IndexOutOfBoundsException e) {
            // jBCrypt 0.4 throws these for anything that is not a $2a$ hash it can parse:
            // plain text, a bare salt, a truncated hash, or a $2b$/$2y$ hash
            // the id lets an operator find the row; a login or email would identify a person
            LOGGER.warn("Stored password hash of user id {} is not a valid bcrypt hash", entity.getId());
            return false;
        }
    }

    @Override
    public String createNewPassword(String passwd) {
        return BCrypt.hashpw(passwd, BCrypt.gensalt(HASHING_ROUNDS, RANDOM));
    }

}

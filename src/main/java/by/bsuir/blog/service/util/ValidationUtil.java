package by.bsuir.blog.service.util;

import java.util.regex.Pattern;

import by.bsuir.blog.dto.Post;
import by.bsuir.blog.service.exception.ValidationException;

public class ValidationUtil {

    /** u_email and u_login are VARCHAR(50); MySQL counts characters (code points), not bytes */
    private static final int MAX_EMAIL_LENGTH = 50;
    private static final int MAX_LOGIN_LENGTH = 50;
    /** ui_name and ui_surname are VARCHAR(50) */
    private static final int MAX_NAME_LENGTH = 50;
    /** ui_bio is VARCHAR(500) */
    public static final int MAX_BIO_LENGTH = 500;
    /** p_title is VARCHAR(75) */
    private static final int MAX_POST_TITLE_LENGTH = 75;

    /** something@something without whitespace; deliberately loose */
    private static final Pattern EMAIL = Pattern.compile("[^\\s@]+@[^\\s@]+");

    public static <T> void isPresented(T t) throws ValidationException {
        if (t == null)
            throw new ValidationException("null reference");
    }

    public static void isZeroOrLess(long x) throws ValidationException {
        if (x <= 0)
            throw new ValidationException("less or equal zero");
    }

    public static void isZeroLength(String str) throws ValidationException {
        ValidationUtil.isPresented(str);
        if (str.length() == 0)
            throw new ValidationException("zero length");
    }

    public static void isValidEmail(String email) throws ValidationException {
        ValidationUtil.isZeroLength(email);
        if (email.codePointCount(0, email.length()) > MAX_EMAIL_LENGTH)
            throw new ValidationException("email longer than " + MAX_EMAIL_LENGTH);
        if (!EMAIL.matcher(email).matches())
            throw new ValidationException("not an email address");
    }

    public static void isValidPassword(String passwd) throws ValidationException {
        ValidationUtil.isZeroLength(passwd);
    }

    /**
     * Any characters, HTML included (views escape it), but no control characters and no
     * whitespace at either end, so that " admin" cannot pass for "admin".
     */
    public static void isValidLogin(String login) throws ValidationException {
        ValidationUtil.isZeroLength(login);
        if (login.codePointCount(0, login.length()) > MAX_LOGIN_LENGTH)
            throw new ValidationException("login longer than " + MAX_LOGIN_LENGTH);
        if (isBlank(login.codePointAt(0)) || isBlank(login.codePointBefore(login.length())))
            throw new ValidationException("login starts or ends with whitespace");
        if (login.codePoints().anyMatch(Character::isISOControl))
            throw new ValidationException("login contains a control character");
    }

    /**
     * A first name or surname: null (none), or at most 50 characters without control characters;
     * views escape it
     */
    public static void isValidName(String name) throws ValidationException {
        if (name == null)
            return;
        if (name.codePointCount(0, name.length()) > MAX_NAME_LENGTH)
            throw new ValidationException("name longer than " + MAX_NAME_LENGTH);
        if (name.codePoints().anyMatch(Character::isISOControl))
            throw new ValidationException("name contains a control character");
    }

    /**
     * A member's bio: null (none), or at most {@link #MAX_BIO_LENGTH} characters, where line breaks
     * ({@code \n}) are the only control characters allowed; views print it with blog:paragraphs,
     * which escapes it
     */
    public static void isValidBio(String bio) throws ValidationException {
        if (bio == null)
            return;
        if (bio.codePointCount(0, bio.length()) > MAX_BIO_LENGTH)
            throw new ValidationException("bio longer than " + MAX_BIO_LENGTH);
        if (bio.codePoints().anyMatch(c -> c != '\n' && Character.isISOControl(c)))
            throw new ValidationException("bio contains a control character");
    }

    /** At least one character that is not whitespace, and at most 75 characters */
    public static void isValidPostTitle(String title) throws ValidationException {
        ValidationUtil.isNotBlank(title);
        if (title.codePointCount(0, title.length()) > MAX_POST_TITLE_LENGTH)
            throw new ValidationException("post title longer than " + MAX_POST_TITLE_LENGTH);
    }

    /** Rejects anything but the language code of a post: {@code en} or {@code ru} ({@code Post.LANGUAGES}) */
    public static void isValidPostLanguage(String language) throws ValidationException {
        if (!Post.isLanguage(language))
            throw new ValidationException("not a post language: " + language);
    }

    /** Rejects null, the empty string and a string of whitespace only */
    public static void isNotBlank(String str) throws ValidationException {
        ValidationUtil.isPresented(str);
        if (str.codePoints().allMatch(ValidationUtil::isBlank))
            throw new ValidationException("blank");
    }

    private static boolean isBlank(int codePoint) {
        return Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint);
    }
}

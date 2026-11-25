package by.bsuir.blog.service.util;

import java.security.SecureRandom;

/**
 * Makes the temporary passwords an admin gives a user whose password was reset (plan decision 4:
 * no reset by email). Each is {@link #LENGTH} characters drawn independently and uniformly from
 * {@link #ALPHABET} by a {@link SecureRandom}: about 93 bits, far more than an online guess can
 * reach, and short enough to read out or type. The alphabet leaves out characters that are easy to
 * mistake for each other (0 O o, 1 l I).
 * <p>
 * A temporary password is shown once to the admin and never stored or logged in clear: only its
 * bcrypt hash is kept, like any password.
 */
public final class PasswordGenerator {

    /** Letters and digits without 0, O, o, 1, l and I */
    public static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";

    public static final int LENGTH = 16;

    private final SecureRandom random;

    /**
     * @param random
     *            the source of randomness; the application passes a new {@code SecureRandom()}, tests a
     *            seeded or counting one
     */
    public PasswordGenerator(SecureRandom random) {
        this.random = random;
    }

    public String generate() {
        char[] password = new char[LENGTH];
        for (int i = 0; i < LENGTH; i++) {
            // nextInt(bound) is uniform: it rejects the values that would bias the remainder
            password[i] = ALPHABET.charAt(this.random.nextInt(ALPHABET.length()));
        }
        return new String(password);
    }
}

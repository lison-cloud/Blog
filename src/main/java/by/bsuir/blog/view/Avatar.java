package by.bsuir.blog.view;

import java.util.Locale;

/**
 * The avatar of a member, made from their login alone: one or two initials on a colour chosen by the
 * login (the EL functions {@code blog:avatarInitials} and {@code blog:avatarColour}, printed by
 * {@code fragment/userDetail.jspf}). Nothing is fetched from another server: a service such as
 * Gravatar would be sent a hash of the member's email with every page view, and needs nothing the blog
 * has. The avatar is decoration beside the member's name (hidden from screen readers).
 * <p>
 * The colours are the classes {@code avatar-0} to {@code avatar-7} of {@code main.css}, each a
 * background with white text of at least 4.5:1 (listed there). The colour is fixed by the login,
 * compared without case as logins are, so a member keeps it on every page and every server; a new
 * login may give a new one.
 */
public final class Avatar {

    /** How many colours there are: the classes avatar-0 to avatar-(COLOURS - 1) of main.css */
    public static final int COLOURS = 8;

    private Avatar() {
    }

    /**
     * One or two capital initials of the login: its first letter or digit, and the first letter that
     * starts a later part of it, after a character that is no letter or digit ({@code john_doe},
     * {@code john.doe}) or as a capital after a small letter ({@code johnDoe}); "JD" for these, "A" for
     * {@code Andrey2008}, "М" for {@code мегуми}. A login without letters or digits gives its first
     * character; an empty one an empty string.
     */
    public static String initials(String login) {
        if (login == null || login.isEmpty()) {
            return "";
        }
        int first = -1;
        int second = -1;
        int previous = -1;
        for (int i = 0; i < login.length();) {
            int c = login.codePointAt(i);
            i += Character.charCount(c);
            if (first < 0) {
                if (Character.isLetterOrDigit(c)) {
                    first = c;
                }
            } else if (Character.isLetter(c) && (!Character.isLetterOrDigit(previous)
                    || (Character.isUpperCase(c) && Character.isLowerCase(previous)))) {
                second = c;
                break;
            }
            previous = c;
        }
        if (first < 0) {
            first = login.codePointAt(0);
        }
        StringBuilder initials = new StringBuilder().appendCodePoint(first);
        if (second >= 0) {
            initials.appendCodePoint(second);
        }
        return initials.toString().toUpperCase(Locale.ROOT);
    }

    /**
     * The number of the login's colour, from 0 to {@link #COLOURS} - 1: the login's hash, without
     * case. {@code String.hashCode} is specified by the Java platform, so it is the same everywhere.
     */
    public static int colour(String login) {
        return login == null ? 0 : Math.floorMod(login.toLowerCase(Locale.ROOT).hashCode(), COLOURS);
    }
}

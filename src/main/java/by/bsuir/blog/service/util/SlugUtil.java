package by.bsuir.blog.service.util;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Makes the URL name of a post (its slug) from its title: lower-case ASCII letters and digits
 * separated by single hyphens. Cyrillic is transliterated letter by letter ("Привет, мир!" becomes
 * "privet-mir"), accents are dropped ("Café" becomes "cafe"), and every other character separates
 * words. The result has at most {@link #MAX_LENGTH} characters, so that a "-2" suffix still fits
 * {@code p_slug} (VARCHAR(100)).
 */
public final class SlugUtil {

    /** The longest slug this makes; p_slug holds 100, which leaves room for a suffix */
    public static final int MAX_LENGTH = 80;

    /** For a title with nothing to transliterate, such as "!!!" or Chinese */
    static final String FALLBACK = "post";

    /** Lower-case Cyrillic letters and their Latin spelling (Russian, plus the Belarusian and Ukrainian letters) */
    private static final Map<Character, String> CYRILLIC = new HashMap<>();

    static {
        String[][] letters = { { "а", "a" }, { "б", "b" }, { "в", "v" }, { "г", "g" }, { "д", "d" }, { "е", "e" },
                { "ё", "e" }, { "ж", "zh" }, { "з", "z" }, { "и", "i" }, { "й", "y" }, { "к", "k" }, { "л", "l" },
                { "м", "m" }, { "н", "n" }, { "о", "o" }, { "п", "p" }, { "р", "r" }, { "с", "s" }, { "т", "t" },
                { "у", "u" }, { "ф", "f" }, { "х", "kh" }, { "ц", "ts" }, { "ч", "ch" }, { "ш", "sh" },
                { "щ", "shch" }, { "ъ", "" }, { "ы", "y" }, { "ь", "" }, { "э", "e" }, { "ю", "yu" }, { "я", "ya" },
                { "і", "i" }, { "ў", "u" }, { "ї", "yi" }, { "є", "ye" }, { "ґ", "g" } };
        for (String[] letter : letters) {
            CYRILLIC.put(letter[0].charAt(0), letter[1]);
        }
    }

    private SlugUtil() {
    }

    /** The slug for this title; never empty */
    public static String slugOf(String title) {
        return slugOf(title, FALLBACK);
    }

    /**
     * The slug for this title, or {@code fallback} if nothing in it can be spelt in ASCII (a category
     * named "!!!" is "category", not "post")
     */
    public static String slugOf(String title, String fallback) {
        StringBuilder slug = new StringBuilder();
        // NFC, so that "й" and "ё" are one character each, as in the table
        String text = Normalizer.normalize(title == null ? "" : title, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        boolean separator = false;
        for (int i = 0; i < text.length(); i++) {
            String latin = latin(text.charAt(i));
            if (latin == null) {
                // anything else separates words; leading separators are dropped
                separator = slug.length() > 0;
                continue;
            }
            if (latin.isEmpty()) {
                continue;
            }
            if (separator) {
                slug.append('-');
                separator = false;
            }
            slug.append(latin);
        }
        return slug.length() == 0 ? fallback : shorten(slug.toString());
    }

    /**
     * The Latin spelling of a lower-case character: itself for a-z and 0-9, the table's for Cyrillic,
     * the base letter for an accented Latin letter ("é" splits into "e" and an accent in NFD), and
     * null for anything else
     */
    private static String latin(char c) {
        String cyrillic = CYRILLIC.get(c);
        if (cyrillic != null) {
            return cyrillic;
        }
        StringBuilder ascii = new StringBuilder();
        for (char part : Normalizer.normalize(String.valueOf(c), Normalizer.Form.NFD).toCharArray()) {
            if ((part >= 'a' && part <= 'z') || (part >= '0' && part <= '9')) {
                ascii.append(part);
            } else if (Character.getType(part) != Character.NON_SPACING_MARK) {
                return null;
            }
        }
        return ascii.length() == 0 ? null : ascii.toString();
    }

    /** Cuts the slug to MAX_LENGTH, at a hyphen if there is one in the second half */
    private static String shorten(String slug) {
        if (slug.isEmpty()) {
            return FALLBACK;
        }
        if (slug.length() <= MAX_LENGTH) {
            return slug;
        }
        String cut = slug.substring(0, MAX_LENGTH);
        int hyphen = cut.lastIndexOf('-');
        if (slug.charAt(MAX_LENGTH) != '-' && hyphen >= MAX_LENGTH / 2) {
            cut = cut.substring(0, hyphen);
        }
        return cut.endsWith("-") ? cut.substring(0, cut.length() - 1) : cut;
    }

    /** The n-th candidate for a slug that is taken: "slug-2", "slug-3", ... */
    public static String withSuffix(String slug, int n) {
        return slug + "-" + n;
    }

}

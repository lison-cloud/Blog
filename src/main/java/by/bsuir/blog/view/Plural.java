package by.bsuir.blog.view;

/**
 * Chooses the message for a number in the reader's language: "1 comment" but "2 comments" in
 * English, and in Russian "1 комментарий", "2 комментария", "5 комментариев", "21 комментарий". A
 * {@code choice} format in the bundle cannot say the Russian rule (it depends on the last one and
 * two digits), so the views ask this class for the key and the bundles hold one message per form:
 * {@code <base>.one}, {@code <base>.few} and {@code <base>.many}, each in both bundles (in English
 * {@code few} and {@code many} are the same). Views call it as {@code blog:plural}:
 * {@code <fmt:message key="${blog:plural('blog.commentcount', n, pageLang)}"><fmt:param value="${n}" /></fmt:message>}.
 * <p>
 * The forms are those of the Unicode CLDR plural rules for whole numbers: Russian {@code one} is a
 * number ending in 1 but not in 11, {@code few} one ending in 2, 3 or 4 but not in 12, 13 or 14, and
 * {@code many} every other; English {@code one} is 1 only.
 */
public final class Plural {

    public static final String ONE = "one";
    public static final String FEW = "few";
    public static final String MANY = "many";

    private Plural() {
    }

    /** The key of the message for {@code count} in {@code language} ({@code ru}, else English) */
    public static String key(String base, long count, String language) {
        return base + "." + form(count, language);
    }

    /** {@link #ONE}, {@link #FEW} or {@link #MANY}: the form {@code count} takes in {@code language} */
    public static String form(long count, String language) {
        long n = Math.abs(count);
        if (!"ru".equals(language)) {
            return n == 1 ? ONE : MANY;
        }
        long lastDigit = n % 10;
        long lastTwo = n % 100;
        if (lastDigit == 1 && lastTwo != 11) {
            return ONE;
        }
        if (lastDigit >= 2 && lastDigit <= 4 && (lastTwo < 12 || lastTwo > 14)) {
            return FEW;
        }
        return MANY;
    }
}

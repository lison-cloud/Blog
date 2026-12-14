package by.bsuir.blog.view;

import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * The name of an archive month in the reader's language, "December 2021" or "Декабрь 2021": the
 * month's standalone name (the nominative "декабрь", not the "декабря" of a date) with a capital
 * letter, as a title or a list item starts, and the year. Views call it as {@code blog:monthName}.
 */
public final class MonthName {

    private MonthName() {
    }

    /**
     * @param language
     *            {@code ru}, or anything else for English
     */
    public static String of(int year, int month, String language) {
        Locale locale = "ru".equals(language) ? new Locale("ru") : Locale.ENGLISH;
        String name = YearMonth.of(year, month).format(DateTimeFormatter.ofPattern("LLLL yyyy", locale));
        return name.substring(0, 1).toUpperCase(locale) + name.substring(1);
    }
}

package by.bsuir.blog.view;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class MonthNameTest {

    @Test
    void testEnglishNamesTheMonthAndYear() {
        assertEquals("December 2021", MonthName.of(2021, 12, "en"));
        assertEquals("January 2026", MonthName.of(2026, 1, null));
    }

    @Test
    void testRussianUsesTheNominativeWithACapitalLetter() {
        assertEquals("Декабрь 2021", MonthName.of(2021, 12, "ru"));
        assertEquals("Май 2026", MonthName.of(2026, 5, "ru"));
        assertEquals("Март 2014", MonthName.of(2014, 3, "ru"));
    }
}

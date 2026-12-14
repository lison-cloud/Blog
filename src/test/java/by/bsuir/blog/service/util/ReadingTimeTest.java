package by.bsuir.blog.service.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.view.Markdown;

class ReadingTimeTest {

    @Test
    void testCountsTheWordsOfTheTextWithoutTheMarkup() {
        assertEquals(0, ReadingTime.words(null));
        assertEquals(0, ReadingTime.words(""));
        assertEquals(0, ReadingTime.words("---\n\n- - -\n\n> *"));
        assertEquals(3, ReadingTime.words("one two three"));
        assertEquals(4, ReadingTime.words("## A **bold** [link](https://example.com/very/long/path) here"));
        // a list's bullets and a lone dash are no words; numbers and code are
        assertEquals(5, ReadingTime.words("- first\n- second — 2021\n\n```\nint x;\n```"));
    }

    @Test
    void testCountsRussianWordsAndWordsWithPunctuation() {
        assertEquals(5, ReadingTime.words("Не секрет, что многие Java-программисты"));
        assertEquals(3, ReadingTime.words("«Это невозможно» — думаю"));
    }

    /** The text counted is the one an excerpt shows (view.Markdown.text) */
    @Test
    void testCountsTheSameWordsAsThePlainTextOfTheMarkdown() {
        String[] samples = { "# Title\n\nSome *text* with [a link](http://x.example) and `code`.\n\n1. one\n2. two",
                "> quoted **bold** words\n\n    indented code block\n\n<div>raw html</div>",
                "Не секрет, что многие Java-программисты, начиная свой путь в индустрии, уделяют внимание" };
        for (String sample : samples) {
            assertEquals(ReadingTime.wordsOfText(Markdown.text(sample)), ReadingTime.words(sample), sample);
        }
    }

    @Test
    void testMinutesAreRoundedUpAndAtLeastOne() {
        assertEquals(1, ReadingTime.minutes(0));
        assertEquals(1, ReadingTime.minutes(1));
        assertEquals(1, ReadingTime.minutes(ReadingTime.WORDS_PER_MINUTE));
        assertEquals(2, ReadingTime.minutes(ReadingTime.WORDS_PER_MINUTE + 1));
        assertEquals(5, ReadingTime.minutes(1000));
    }
}

package by.bsuir.blog.mapper.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.mapper.BookMetadata;

class QueryUtilsTest {

    @Test
    void testColsListsColumnsSeparatedByCommas() {
        assertEquals("b_id,b_title,b_pages", QueryUtils.cols(BookMetadata.book()));
    }

    @Test
    void testValsHasOnePlaceholderPerColumn() {
        assertEquals("?,?,?", QueryUtils.vals(BookMetadata.book()));
    }

    @Test
    void testContainingWrapsTheTextInWildcards() {
        assertEquals("%pool%", QueryUtils.containing("pool"));
        assertEquals("%%", QueryUtils.containing(""));
        assertEquals("%Пулы соединений%", QueryUtils.containing("Пулы соединений"));
    }

    @Test
    void testContainingEscapesTheWildcardsAndTheEscapeCharacter() {
        assertEquals("%100\\%%", QueryUtils.containing("100%"));
        assertEquals("%snake\\_case%", QueryUtils.containing("snake_case"));
        assertEquals("%C:\\\\temp%", QueryUtils.containing("C:\\temp"));
        assertEquals("%\\\\\\%\\_%", QueryUtils.containing("\\%_"));
    }

    @Test
    void testContainingLeavesQuotesToTheParameter() {
        // the pattern is a parameter value, so quotes need no escaping
        assertEquals("%it's \"quoted\"%", QueryUtils.containing("it's \"quoted\""));
    }
}

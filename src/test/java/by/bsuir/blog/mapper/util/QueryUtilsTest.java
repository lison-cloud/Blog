package by.bsuir.blog.mapper.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.mapper.BookMetadata;

class QueryUtilsTest {

    @Test
    void testColsListsColumnsSeparatedByCommas() {
        assertEquals("b_id,b_title,b_pages", QueryUtils.cols(new BookMetadata()));
    }

    @Test
    void testValsHasOnePlaceholderPerColumn() {
        assertEquals("?,?,?", QueryUtils.vals(new BookMetadata()));
    }
}

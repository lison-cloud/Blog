package by.bsuir.blog.mapper.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.mapper.Book;
import by.bsuir.blog.mapper.BookMetadata;
import by.bsuir.blog.mapper.Statement;
import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.mapper.exception.CriteriaInsertException;
import by.bsuir.blog.mapper.exception.InvalidQueryException;

class CriteriaInsertImplTest {

    private final Table table = BookMetadata.book();

    @Test
    void testGetCriteriaRejectsNullTable() {
        assertThrows(CriteriaInsertException.class, () -> CriteriaInsertImpl.getCriteria(null));
    }

    @Test
    void testValuesInsertsEveryColumnExceptTheId() throws Exception {
        Statement st = CriteriaInsertImpl.getCriteria(table)
                .values(new Book(7, "Dune", 412))
                .statement();

        assertEquals("INSERT INTO book(b_title,b_pages) VALUES (?,?)", st.statement());
        assertEquals(Arrays.asList("Dune", 412), st.statementValue());
    }

    @Test
    void testValuesBindsNullForNullableColumn() throws Exception {
        Statement st = CriteriaInsertImpl.getCriteria(table)
                .values(new Book(0, "Dune", null))
                .statement();

        assertEquals("INSERT INTO book(b_title,b_pages) VALUES (?,?)", st.statement());
        assertEquals(Arrays.asList("Dune", null), st.statementValue());
    }

    @Test
    void testMissingValueOfNonNullableColumnMakesTheQueryInvalid() throws Exception {
        CriteriaInsertImpl ci = (CriteriaInsertImpl) CriteriaInsertImpl.getCriteria(table)
                .values(new Book(0, null, 412));

        InvalidQueryException e = assertThrows(InvalidQueryException.class, ci::validate);
        assertTrue(e.getMessage().contains("book.b_title"), e.getMessage());
        assertThrows(IllegalStateException.class, ci::statement);
    }

    @Test
    void testNullObjectMakesTheQueryInvalid() throws Exception {
        CriteriaInsertImpl ci = (CriteriaInsertImpl) CriteriaInsertImpl.getCriteria(table).values(null);

        assertThrows(InvalidQueryException.class, ci::validate);
    }
}

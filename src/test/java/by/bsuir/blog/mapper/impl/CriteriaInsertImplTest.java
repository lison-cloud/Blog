package by.bsuir.blog.mapper.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.mapper.Book;
import by.bsuir.blog.mapper.BookMetadata;
import by.bsuir.blog.mapper.Statement;
import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.mapper.exception.CriteriaInsertException;

class CriteriaInsertImplTest {

    private final Table table = new BookMetadata();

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
}

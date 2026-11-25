package by.bsuir.blog.mapper.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.mapper.Book;
import by.bsuir.blog.mapper.BookMetadata;
import by.bsuir.blog.mapper.Statement;
import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.mapper.exception.CriteriaUpdateException;

class CriteriaUpdateImplTest {

    private final Table table = new BookMetadata();

    @Test
    void testCriteriaRejectsNullTable() {
        assertThrows(CriteriaUpdateException.class, () -> CriteriaUpdateImpl.criteria(null));
    }

    @Test
    void testSetWritesEveryColumnExceptTheId() throws Exception {
        Statement st = CriteriaUpdateImpl.criteria(table)
                .set(new Book(7, "Dune", 412))
                .where(PredicateImpl.getPredicate("b_id", 7L, "="))
                .statement();

        assertEquals("UPDATE book SET b_title=?,b_pages=? WHERE b_id=?", st.statement());
        assertEquals(Arrays.asList("Dune", 412, 7L), st.statementValue());
    }

    @Test
    void testSetBindsNullForNullableColumn() throws Exception {
        Statement st = CriteriaUpdateImpl.criteria(table)
                .set(new Book(7, "Dune", null))
                .where(PredicateImpl.getPredicate("b_id", 7L, "="))
                .statement();

        assertEquals("UPDATE book SET b_title=?,b_pages=? WHERE b_id=?", st.statement());
        assertEquals(Arrays.asList("Dune", null, 7L), st.statementValue());
    }

}

package by.bsuir.blog.mapper.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.mapper.BookMetadata;
import by.bsuir.blog.mapper.CriteriaSelect;
import by.bsuir.blog.mapper.Statement;
import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.mapper.exception.CriteriaSelectException;

class CriteriaSelectImplTest {

    private final Table table = BookMetadata.book();

    @Test
    void testCriteriaRejectsNullTable() {
        assertThrows(CriteriaSelectException.class, () -> CriteriaSelectImpl.criteria(null));
    }

    @Test
    void testTableReturnsTheTableGiven() throws Exception {
        CriteriaSelect<Object> cs = CriteriaSelectImpl.criteria(table);

        assertSame(table, cs.table());
    }

    @Test
    void testSelectListsAllColumns() throws Exception {
        Statement st = CriteriaSelectImpl.criteria(table).select().statement();

        assertEquals("SELECT b_id,b_title,b_pages FROM book", st.statement());
        assertTrue(st.statementValue().isEmpty());
    }

    @Test
    void testWhereAddsPlaceholderAndValue() throws Exception {
        Statement st = CriteriaSelectImpl.criteria(table)
                .select()
                .where(PredicateImpl.getPredicate("b_title", "Dune", "="))
                .statement();

        assertEquals("SELECT b_id,b_title,b_pages FROM book WHERE b_title=?", st.statement());
        assertEquals(Arrays.asList("Dune"), st.statementValue());
    }

    @Test
    void testOrderByAscending() throws Exception {
        Statement st = CriteriaSelectImpl.criteria(table)
                .select()
                .orderBy("b_title", true)
                .statement();

        assertEquals("SELECT b_id,b_title,b_pages FROM book ORDER BY b_title", st.statement());
    }

    @Test
    void testOrderByDescending() throws Exception {
        Statement st = CriteriaSelectImpl.criteria(table)
                .select()
                .orderBy("b_title", false)
                .statement();

        assertEquals("SELECT b_id,b_title,b_pages FROM book ORDER BY b_title DESC", st.statement().trim());
    }

    @Test
    void testClausesComeOutInSqlOrderWhateverTheCallOrder() throws Exception {
        Statement st = CriteriaSelectImpl.criteria(table)
                .orderBy("b_title", true)
                .where(PredicateImpl.getPredicate("b_pages", 300, "="))
                .select()
                .statement();

        assertEquals("SELECT b_id,b_title,b_pages FROM book WHERE b_pages=? ORDER BY b_title", st.statement());
        assertEquals(Arrays.asList(300), st.statementValue());
    }
}

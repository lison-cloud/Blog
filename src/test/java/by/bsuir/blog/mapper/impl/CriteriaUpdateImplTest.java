package by.bsuir.blog.mapper.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.mapper.Book;
import by.bsuir.blog.mapper.BookMetadata;
import by.bsuir.blog.mapper.Statement;
import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.mapper.exception.CriteriaUpdateException;
import by.bsuir.blog.mapper.exception.InvalidQueryException;

class CriteriaUpdateImplTest {

    private final Table table = BookMetadata.book();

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

    @Test
    void testSetWithColumnsWritesOnlyThoseColumns() throws Exception {
        Statement st = CriteriaUpdateImpl.criteria(table)
                .set(new Book(7, null, 500), Collections.singleton("b_pages"))
                .where(PredicateImpl.getPredicate("b_id", 7L, "="))
                .statement();

        // b_title is null in the object but not written, so it is not checked either
        assertEquals("UPDATE book SET b_pages=? WHERE b_id=?", st.statement());
        assertEquals(Arrays.asList(500, 7L), st.statementValue());
    }

    @Test
    void testSetWithColumnsKeepsTheTablesColumnOrder() throws Exception {
        Set<String> columns = new LinkedHashSet<>(Arrays.asList("b_pages", "b_title"));

        Statement st = CriteriaUpdateImpl.criteria(table)
                .set(new Book(7, "Dune", 412), columns)
                .where(PredicateImpl.getPredicate("b_id", 7L, "="))
                .statement();

        assertEquals("UPDATE book SET b_title=?,b_pages=? WHERE b_id=?", st.statement());
        assertEquals(Arrays.asList("Dune", 412, 7L), st.statementValue());
    }

    @Test
    void testSetWithColumnsRejectsTheIdUnknownColumnsAndAnEmptySet() throws Exception {
        assertInvalid(Collections.singleton("b_id"), "b_id");
        assertInvalid(Collections.singleton("b_author"), "b_author");
        assertInvalid(Collections.emptySet(), "No columns");
        assertInvalid(null, "No columns");
    }

    @Test
    void testSetWithColumnsChecksTheValuesOfThoseColumns() throws Exception {
        CriteriaUpdateImpl cu = (CriteriaUpdateImpl) CriteriaUpdateImpl.criteria(table)
                .set(new Book(7, null, 412), Collections.singleton("b_title"));

        InvalidQueryException e = assertThrows(InvalidQueryException.class, cu::validate);
        assertTrue(e.getMessage().contains("book.b_title"), e.getMessage());
    }

    private void assertInvalid(Set<String> columns, String expectedInMessage) throws Exception {
        CriteriaUpdateImpl cu = (CriteriaUpdateImpl) CriteriaUpdateImpl.criteria(table)
                .set(new Book(7, "Dune", 412), columns);

        InvalidQueryException e = assertThrows(InvalidQueryException.class, cu::validate);
        assertTrue(e.getMessage().contains(expectedInMessage), e.getMessage());
    }

}

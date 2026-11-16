package by.bsuir.blog.mapper.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.mapper.Book;
import by.bsuir.blog.mapper.BookMetadata;
import by.bsuir.blog.mapper.Statement;
import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.mapper.exception.CriteriaUpdateException;

/*
 * The exact SET clause is not asserted: it currently includes the id column
 * (review D1), which is a defect, not behaviour to lock in.
 */
class CriteriaUpdateImplTest {

    private final Table table = new BookMetadata();

    @Test
    void testCriteriaRejectsNullTable() {
        assertThrows(CriteriaUpdateException.class, () -> CriteriaUpdateImpl.criteria(null));
    }

    @Test
    void testSetAndWhereProduceUpdateOfTheTable() throws Exception {
        String sql = CriteriaUpdateImpl.criteria(table)
                .set(new Book(7, "Dune", 412))
                .where(PredicateImpl.getPredicate("b_id", 7L, "="))
                .statement()
                .statement();

        assertTrue(sql.startsWith("UPDATE book SET "), sql);
        assertTrue(sql.contains("b_title=?"), sql);
        assertTrue(sql.contains("b_pages=?"), sql);
        assertTrue(sql.endsWith(" WHERE b_id=?"), sql);
    }

    @Test
    void testWhereValueIsBoundAfterTheSetValues() throws Exception {
        Statement st = CriteriaUpdateImpl.criteria(table)
                .set(new Book(7, "Dune", 412))
                .where(PredicateImpl.getPredicate("b_id", 7L, "="))
                .statement();

        List<Object> values = st.statementValue();
        assertEquals(countPlaceholders(st.statement()), values.size());
        assertEquals(7L, values.get(values.size() - 1));
        assertTrue(values.contains("Dune"));
        assertTrue(values.contains(412));
    }

    private static int countPlaceholders(String sql) {
        int count = 0;
        for (char c : sql.toCharArray()) {
            if (c == '?') {
                count++;
            }
        }
        return count;
    }
}

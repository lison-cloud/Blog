package by.bsuir.blog.mapper.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.mapper.BookMetadata;
import by.bsuir.blog.mapper.Statement;
import by.bsuir.blog.mapper.exception.CriteriaDeleteException;

class CriteriaDeleteImplTest {

    @Test
    void testCriteriaRejectsNullTable() {
        assertThrows(CriteriaDeleteException.class, () -> CriteriaDeleteImpl.criteria(null));
    }

    @Test
    void testWhereDeletesMatchingRows() throws Exception {
        Statement st = CriteriaDeleteImpl.criteria(BookMetadata.book())
                .where(PredicateImpl.getPredicate("b_id", 7L, "="))
                .statement();

        assertEquals("DELETE FROM book WHERE b_id=?", st.statement());
        assertEquals(Arrays.asList(7L), st.statementValue());
    }
}

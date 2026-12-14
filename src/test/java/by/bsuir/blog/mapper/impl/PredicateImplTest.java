package by.bsuir.blog.mapper.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.mapper.Predicate;
import by.bsuir.blog.mapper.exception.PredicateException;

class PredicateImplTest {

    @Test
    void testGetPredicateJoinsFieldOperatorAndPlaceholder() throws Exception {
        Predicate p = PredicateImpl.getPredicate("b_title", "Dune", "=");

        assertEquals("b_title=?", p.predicate());
        assertEquals("Dune", p.value());
    }

    @Test
    void testGetPredicateKeepsNullValue() throws Exception {
        Predicate p = PredicateImpl.getPredicate("b_pages", null, "=");

        assertEquals("b_pages=?", p.predicate());
        assertNull(p.value());
    }

    @Test
    void testGetPredicateRejectsNullFieldOrOperator() {
        assertThrows(PredicateException.class, () -> PredicateImpl.getPredicate(null, "Dune", "="));
        assertThrows(PredicateException.class, () -> PredicateImpl.getPredicate("b_title", "Dune", null));
    }
}

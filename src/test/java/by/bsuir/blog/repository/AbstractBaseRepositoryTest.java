package by.bsuir.blog.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.mapper.exception.MapperException;
import by.bsuir.blog.mapper.exception.QueryExecutorException;
import by.bsuir.blog.repository.exception.DuplicateKeyException;
import by.bsuir.blog.repository.exception.RepositoryException;

class AbstractBaseRepositoryTest {

    /** As the mapper reports a failed statement: MapperException, QueryExecutorException, SQLException */
    private static MapperException failed(SQLException e) {
        return new MapperException(new QueryExecutorException("Statement failed", e));
    }

    @Test
    void testDuplicateEntryBecomesDuplicateKeyException() {
        MapperException e = failed(new SQLIntegrityConstraintViolationException(
                "Duplicate entry 'java' for key 'tag.t_title'", "23000", 1062));

        RepositoryException translated = AbstractBaseRepository.translate(e);

        assertTrue(translated instanceof DuplicateKeyException);
        assertSame(e, translated.getCause());
        assertEquals("Duplicate entry 'java' for key 'tag.t_title'", translated.getMessage());
    }

    @Test
    void testOtherConstraintViolationsStayRepositoryExceptions() {
        // a foreign key violation has the same SQLState as a duplicate entry
        MapperException e = failed(new SQLIntegrityConstraintViolationException(
                "Cannot add or update a child row: a foreign key constraint fails", "23000", 1452));

        RepositoryException translated = AbstractBaseRepository.translate(e);

        assertFalse(translated instanceof DuplicateKeyException);
        assertSame(e, translated.getCause());
        assertFalse(AbstractBaseRepository.translate(new MapperException("no connection")) instanceof DuplicateKeyException);
    }

}

package by.bsuir.blog.health;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.mapper.exception.ConnectionPoolException;

class DatabaseReadinessTest {

    @Test
    void testReadyWhenThePoolLendsAConnectionWhichGoesStraightBack() {
        FakePool pool = new FakePool();

        assertTrue(new DatabaseReadiness(pool).isReady());
        assertEquals(1, pool.borrowed());
        assertEquals(1, pool.freed());
        assertEquals(0, pool.discarded());
    }

    @Test
    void testNotReadyWhenThePoolCannotLendAndReadyAgainOnceItCan() {
        FakePool pool = new FakePool().reachable(false);
        DatabaseReadiness readiness = new DatabaseReadiness(pool);

        assertFalse(readiness.isReady());
        assertFalse(readiness.isReady());
        pool.reachable(true);
        assertTrue(readiness.isReady());
        assertEquals(1, pool.freed());
    }

    @Test
    void testDescribesTheCausesOnOneLineWithoutAStackTrace() {
        String text = DatabaseReadiness.describe(new ConnectionPoolException("Cannot open a database connection",
                new SQLException("Communications link failure\n\nThe last packet was sent 0 ms ago.")));

        assertEquals("ConnectionPoolException: Cannot open a database connection"
                + " <- SQLException: Communications link failure The last packet was sent 0 ms ago.", text);
        assertFalse(text.contains("\tat "));
    }
}

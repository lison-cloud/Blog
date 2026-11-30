package by.bsuir.blog.mapper.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import by.bsuir.blog.mapper.Book;
import by.bsuir.blog.mapper.BookMetadata;
import by.bsuir.blog.mapper.CriteriaBuilder;
import by.bsuir.blog.mapper.CriteriaDelete;
import by.bsuir.blog.mapper.CriteriaInsert;
import by.bsuir.blog.mapper.CriteriaSelect;
import by.bsuir.blog.mapper.CriteriaUpdate;
import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.mapper.exception.InvalidQueryException;
import by.bsuir.blog.mapper.exception.MapperException;
import by.bsuir.blog.mapper.exception.QueryExecutorException;

class EntityManagerImplTest {

    private final Table table = BookMetadata.book();
    private final RecordingExecutor executor = new RecordingExecutor();
    private final EntityManagerImpl em = new EntityManagerImpl(this.executor);
    private final CriteriaBuilder cb = this.em.criteriaBuilder();

    @Test
    void testAddInsertsEveryColumnExceptTheIdAndReturnsTheKey() throws Exception {
        long key = this.em.add(this.table, new Book(0, "Dune", 412));

        assertEquals(42L, key);
        assertEquals("INSERT INTO book(b_title,b_pages) VALUES (?,?)", this.executor.onlySql());
        assertEquals(Arrays.asList("Dune", 412), this.executor.onlyValues());
    }

    @Test
    void testUpdateSetsEveryColumnButTheIdAndSelectsTheRowByItsId() throws Exception {
        this.em.update(this.table, new Book(7, "Dune", 412));

        assertEquals("UPDATE book SET b_title=?,b_pages=? WHERE b_id=?", this.executor.onlySql());
        assertEquals(Arrays.asList("Dune", 412, 7L), this.executor.onlyValues());
    }

    @Test
    void testUpdateOfChosenColumnsWritesOnlyThose() throws Exception {
        this.em.update(this.table, new Book(7, null, 500), Collections.singleton("b_pages"));

        assertEquals("UPDATE book SET b_pages=? WHERE b_id=?", this.executor.onlySql());
        assertEquals(Arrays.asList(500, 7L), this.executor.onlyValues());
    }

    @Test
    void testUpdateOfTheIdColumnIsChecked() {
        assertThrows(InvalidQueryException.class,
                () -> this.em.update(this.table, new Book(7, "Dune", 412), Collections.singleton("b_id")));
        assertTrue(this.executor.statements.isEmpty());
    }

    @Test
    void testFindAndRemoveSelectTheRowByItsId() throws Exception {
        this.em.find(this.table, 7L);
        this.em.remove(this.table, 7L);

        assertEquals("SELECT b_id,b_title,b_pages FROM book WHERE b_id=?",
                this.executor.statements.get(0).statement());
        assertEquals("DELETE FROM book WHERE b_id=?", this.executor.statements.get(1).statement());
        assertEquals(Arrays.asList(7L), this.executor.statements.get(1).statementValue());
    }

    @Test
    void testMissingValueOfNonNullableColumnIsCheckedAndNothingRuns() {
        InvalidQueryException add = assertThrows(InvalidQueryException.class,
                () -> this.em.add(this.table, new Book(0, null, 412)));
        InvalidQueryException update = assertThrows(InvalidQueryException.class,
                () -> this.em.update(this.table, new Book(7, null, 412)));

        assertTrue(add.getMessage().contains("book.b_title"), add.getMessage());
        assertTrue(update.getMessage().contains("book.b_title"), update.getMessage());
        assertTrue(this.executor.statements.isEmpty());
    }

    @Test
    void testNullTableIsChecked() {
        assertThrows(InvalidQueryException.class, () -> this.em.add(null, new Book()));
        assertThrows(InvalidQueryException.class, () -> this.em.update(null, new Book()));
        assertThrows(InvalidQueryException.class, () -> this.em.find(null, 1L));
        assertThrows(InvalidQueryException.class, () -> this.em.remove(null, 1L));
        assertThrows(InvalidQueryException.class, () -> this.em.createQuery("SELECT 1", 1L, null));
        assertThrows(InvalidQueryException.class,
                () -> this.em.createQuery("SELECT 1", Arrays.<Object>asList(1L), null));
        assertTrue(this.executor.statements.isEmpty());
    }

    @Test
    void testNullObjectIsChecked() {
        assertThrows(InvalidQueryException.class, () -> this.em.add(this.table, null));
        assertThrows(InvalidQueryException.class, () -> this.em.update(this.table, null));
        assertTrue(this.executor.statements.isEmpty());
    }

    @Test
    void testObjectOfAnotherClassIsChecked() {
        InvalidQueryException add = assertThrows(InvalidQueryException.class,
                () -> this.em.add(this.table, "not a book"));
        InvalidQueryException update = assertThrows(InvalidQueryException.class,
                () -> this.em.update(this.table, "not a book"));

        assertInstanceOf(ClassCastException.class, add.getCause());
        assertInstanceOf(ClassCastException.class, update.getCause());
        assertTrue(this.executor.statements.isEmpty());
    }

    @Test
    void testNullQueryOrSqlIsChecked() {
        assertThrows(InvalidQueryException.class, () -> this.em.createQuery((CriteriaInsert) null));
        assertThrows(InvalidQueryException.class, () -> this.em.createQuery((CriteriaUpdate) null));
        assertThrows(InvalidQueryException.class, () -> this.em.createQuery((CriteriaDelete) null));
        assertThrows(InvalidQueryException.class, () -> this.em.createQuery((CriteriaSelect<Book>) null));
        assertThrows(InvalidQueryException.class, () -> this.em.createQuery((String) null, 1L));
        assertThrows(InvalidQueryException.class,
                () -> this.em.createQuery("DELETE FROM book", (List<Object>) null));
        assertTrue(this.executor.statements.isEmpty());
    }

    @Test
    void testCriteriaBuiltWronglyAreCheckedWhenRun() {
        CriteriaSelect<Book> other = this.cb.createSelect(this.table);
        CriteriaSelect<Book> cs = this.cb.createSelect(this.table);

        // incomplete: no values, no SET clause
        assertThrows(InvalidQueryException.class, () -> this.em.createQuery(this.cb.createInsert(this.table)));
        assertThrows(InvalidQueryException.class, () -> this.em.createQuery(this.cb.createUpdate(this.table)
                .where(this.cb.equal("b_id", 7L))));
        // a null predicate or ORDER BY column
        assertThrows(InvalidQueryException.class,
                () -> this.em.createQuery(this.cb.createDelete(this.table).where(null)));
        assertThrows(InvalidQueryException.class,
                () -> this.em.createQuery(this.cb.<Book>createSelect(this.table).select().orderBy(null, true)));
        // select(criteria) given another query, which it used to ignore
        assertThrows(InvalidQueryException.class, () -> this.em.createQuery(cs.select(other)));
        assertTrue(this.executor.statements.isEmpty());
    }

    @Test
    void testSelectGivenItselfStillWorks() throws Exception {
        CriteriaSelect<Book> cs = this.cb.createSelect(this.table);

        this.em.createQuery(cs.select(cs.where(this.cb.equal("b_title", "Dune"))));

        assertEquals("SELECT b_id,b_title,b_pages FROM book WHERE b_title=?", this.executor.onlySql());
    }

    @Test
    void testFailedStatementIsAMapperExceptionCausedByTheExecutor() {
        this.executor.failure = new QueryExecutorException("Statement failed");

        MapperException e = assertThrows(MapperException.class, () -> this.em.remove(this.table, 7L));

        assertFalse(e instanceof InvalidQueryException);
        assertSame(this.executor.failure, e.getCause());
    }

}

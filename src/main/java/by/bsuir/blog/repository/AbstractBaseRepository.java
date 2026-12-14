package by.bsuir.blog.repository;

import java.io.Serializable;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import by.bsuir.blog.mapper.CriteriaBuilder;
import by.bsuir.blog.mapper.CriteriaSelect;
import by.bsuir.blog.mapper.EntityManager;
import by.bsuir.blog.mapper.Metadata;
import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.mapper.exception.MapperException;
import by.bsuir.blog.repository.exception.DuplicateKeyException;
import by.bsuir.blog.repository.exception.RowInUseException;
import by.bsuir.blog.repository.exception.RepositoryException;

public abstract class AbstractBaseRepository<T extends Serializable>
        implements BaseRepository<T> {

    /** MySQL's ER_DUP_ENTRY: "Duplicate entry ... for key ..." */
    private static final int MYSQL_DUPLICATE_ENTRY = 1062;
    /** MySQL's ER_ROW_IS_REFERENCED_2: "Cannot delete or update a parent row: a foreign key constraint fails" */
    private static final int MYSQL_ROW_IS_REFERENCED = 1451;

    protected final EntityManager entityManager;

    protected final Table table;

    /**
     * @param entityManager
     *            the application's entity manager, shared by all repositories
     * @param metadata
     *            the application's tables, from which the one for {@code entityClass} is taken
     */
    protected AbstractBaseRepository(EntityManager entityManager, Metadata metadata, Class<T> entityClass) {
        this.entityManager = entityManager;
        this.table = metadata.entityTable(entityClass);
    }

    @Override
    public List<T> getAll() throws RepositoryException {
        CriteriaBuilder cb = this.entityManager.criteriaBuilder();
        CriteriaSelect<T> cs = cb.createSelect(this.table);

        try {
            return this.entityManager.createQuery(cs.select()).getResultList();
        } catch (MapperException e) {
            throw new RepositoryException(e);
        }
    }

    /** @throws DuplicateKeyException if a unique column of the row already has its value in another row */
    @Override
    public long add(T t) throws RepositoryException {
        try {
            return this.entityManager.add(table, t);
        } catch (MapperException e) {
            throw translate(e);
        }
    }

    @Override
    public void remove(T t) throws RepositoryException {
        this.removeById(this.table.get(table.id()).get(t));
    }

    @Override
    public Optional<T> find(Object id) throws RepositoryException {
        T t = null;
        try {
            t = this.entityManager.find(this.table, id);
        } catch (MapperException e) {
            throw new RepositoryException(e);
        }
        return Optional.ofNullable(t);
    }

    /** @throws RowInUseException if other rows refer to the row through a foreign key */
    @Override
    public void removeById(Object id) throws RepositoryException {
        try {
            this.entityManager.remove(this.table, id);
        } catch (MapperException e) {
            throw translate(e);
        }
    }

    /** @throws DuplicateKeyException if a unique column of the row already has its value in another row */
    @Override
    public void update(T t) throws RepositoryException {
        try {
            this.entityManager.update(this.table, t);
        } catch (MapperException e) {
            throw translate(e);
        }
    }

    /**
     * A {@link DuplicateKeyException} if the statement broke a unique key, a {@link RowInUseException}
     * if it tried to delete a row that others refer to, else a RepositoryException
     */
    protected static RepositoryException translate(MapperException e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException && ((SQLException) cause).getErrorCode() == MYSQL_DUPLICATE_ENTRY) {
                return new DuplicateKeyException(cause.getMessage(), e);
            }
            if (cause instanceof SQLException && ((SQLException) cause).getErrorCode() == MYSQL_ROW_IS_REFERENCED) {
                return new RowInUseException(cause.getMessage(), e);
            }
        }
        return new RepositoryException(e);
    }

}

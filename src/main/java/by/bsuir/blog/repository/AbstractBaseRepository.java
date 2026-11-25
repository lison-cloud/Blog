package by.bsuir.blog.repository;

import java.io.Serializable;
import java.util.List;
import java.util.Optional;

import by.bsuir.blog.mapper.CriteriaBuilder;
import by.bsuir.blog.mapper.CriteriaSelect;
import by.bsuir.blog.mapper.EntityManager;
import by.bsuir.blog.mapper.Metadata;
import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.mapper.exception.MapperException;
import by.bsuir.blog.repository.exception.RepositoryException;

public abstract class AbstractBaseRepository<T extends Serializable>
        implements BaseRepository<T> {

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

    @Override
    public long add(T t) throws RepositoryException {
        try {
            return this.entityManager.add(table, t);
        } catch (MapperException e) {
            throw new RepositoryException(e);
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

    @Override
    public void removeById(Object id) throws RepositoryException {
        try {
            this.entityManager.remove(this.table, id);
        } catch (MapperException e) {
            throw new RepositoryException(e);
        }
    }

    @Override
    public void update(T t) throws RepositoryException {
        try {
            this.entityManager.update(this.table, t);
        } catch (MapperException e) {
            throw new RepositoryException(e);
        }
    }

}

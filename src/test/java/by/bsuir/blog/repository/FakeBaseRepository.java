package by.bsuir.blog.repository;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import by.bsuir.blog.repository.exception.RepositoryException;

/**
 * An in-memory table behind {@link BaseRepository}: rows keyed by id in insertion order, ids
 * generated from 1 as AUTO_INCREMENT does. It stores the objects it is given, not copies, and it
 * checks no foreign keys, so tests must not rely on it to reject a delete that MySQL would refuse.
 * <p>
 * Public, unlike the other fakes, because the service tests that use it are in another package.
 */
public abstract class FakeBaseRepository<T extends Serializable>
        implements BaseRepository<T> {

    private final Map<Long, T> rows = new LinkedHashMap<>();
    private long nextId = 1;

    protected abstract long idOf(T row);

    protected abstract void setId(T row, long id);

    /** Stores the row under its own id if it has one, as a seed row, or under a new one */
    public T insert(T row) {
        long id = idOf(row);
        if (id == 0) {
            id = this.nextId;
            setId(row, id);
        }
        this.nextId = Math.max(this.nextId, id + 1);
        this.rows.put(id, row);
        return row;
    }

    /** Removes the row with this id, if there is one */
    protected void delete(long id) {
        this.rows.remove(id);
    }

    /** Every row, in id order */
    public List<T> rows() {
        return new ArrayList<>(this.rows.values());
    }

    protected List<T> where(Predicate<T> condition) {
        return this.rows.values().stream().filter(condition).collect(Collectors.toList());
    }

    /** The first row that matches, as getSingleResult returns it */
    protected Optional<T> first(Predicate<T> condition) {
        return this.rows.values().stream().filter(condition).findFirst();
    }

    @Override
    public List<T> getAll() throws RepositoryException {
        return rows();
    }

    @Override
    public long add(T t) throws RepositoryException {
        if (idOf(t) != 0 && this.rows.containsKey(idOf(t))) {
            throw new RepositoryException("Duplicate entry " + idOf(t) + " for key PRIMARY");
        }
        return idOf(insert(t));
    }

    @Override
    public Optional<T> find(Object id) throws RepositoryException {
        return Optional.ofNullable(this.rows.get(((Number) id).longValue()));
    }

    @Override
    public void update(T t) throws RepositoryException {
        if (this.rows.containsKey(idOf(t))) {
            this.rows.put(idOf(t), t);
        }
    }

    @Override
    public void remove(T t) throws RepositoryException {
        removeById(idOf(t));
    }

    @Override
    public void removeById(Object id) throws RepositoryException {
        this.rows.remove(((Number) id).longValue());
    }

}

package by.bsuir.blog.repository;

import java.util.List;
import java.util.Optional;

import by.bsuir.blog.dto.Category;
import by.bsuir.blog.repository.exception.CategoryRepositoryException;
import by.bsuir.blog.repository.exception.DuplicateKeyException;
import by.bsuir.blog.repository.exception.RepositoryException;
import by.bsuir.blog.repository.exception.RowInUseException;

/** The {@code category} table in memory, with its unique, case-insensitive slug */
public final class FakeCategoryRepository
        extends FakeBaseRepository<Category>
        implements CategoryRepository {

    @Override
    protected long idOf(Category row) {
        return row.getId();
    }

    @Override
    protected void setId(Category row, long id) {
        row.setId(id);
    }

    /** Counts the calls of {@link #getAll}, for tests of the category service's cache */
    public int getAllQueries;

    @Override
    public List<Category> getAll() throws RepositoryException {
        this.getAllQueries++;
        return super.getAll();
    }

    /** Like the unique key on c_slug, which compares without case */
    @Override
    public long add(Category category) throws RepositoryException {
        checkSlugFree(category);
        return super.add(category);
    }

    @Override
    public void update(Category category) throws RepositoryException {
        checkSlugFree(category);
        super.update(category);
    }

    private void checkSlugFree(Category category) throws DuplicateKeyException {
        if (first(c -> c.getId() != category.getId() && c.getSlug().equalsIgnoreCase(category.getSlug()))
                .isPresent()) {
            throw new DuplicateKeyException("Duplicate entry '" + category.getSlug() + "' for key 'category.c_slug'");
        }
    }

    /** Without case, as MySQL compares in the schema's collation */
    @Override
    public Optional<Category> getBySlug(String slug) throws CategoryRepositoryException {
        return first(c -> c.getSlug().equalsIgnoreCase(slug));
    }

    @Override
    public Optional<Category> getByTitle(String title) throws CategoryRepositoryException {
        return first(c -> c.getTitle().equalsIgnoreCase(title));
    }

    /** The post table, set by the FakePostRepository built on this, for the foreign key from post */
    private FakePostRepository posts;

    void usedBy(FakePostRepository posts) {
        this.posts = posts;
    }

    /** Like the foreign key from p_c_id: a category that posts use is not deleted */
    @Override
    public void removeById(Object id) throws RepositoryException {
        long category = ((Number) id).longValue();
        if (this.posts != null && this.posts.rows().stream().anyMatch(p -> p.getCategoryId() == category)) {
            throw new RowInUseException("Cannot delete or update a parent row: a foreign key constraint fails", null);
        }
        super.removeById(id);
    }

}

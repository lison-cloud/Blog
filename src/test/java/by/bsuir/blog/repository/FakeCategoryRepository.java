package by.bsuir.blog.repository;

import java.util.Optional;

import by.bsuir.blog.dto.Category;
import by.bsuir.blog.repository.exception.CategoryRepositoryException;

/** The {@code category} table in memory */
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

    @Override
    public Optional<Category> getBySlug(String slug) throws CategoryRepositoryException {
        return first(c -> c.getSlug().equals(slug));
    }

}

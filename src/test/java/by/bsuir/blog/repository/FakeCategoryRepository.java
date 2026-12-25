package by.bsuir.blog.repository;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import by.bsuir.blog.dto.Category;
import by.bsuir.blog.dto.CategoryCount;
import by.bsuir.blog.repository.exception.CategoryRepositoryException;
import by.bsuir.blog.repository.exception.DuplicateKeyException;
import by.bsuir.blog.repository.exception.RepositoryException;
import by.bsuir.blog.repository.exception.RowInUseException;

/** The {@code category} table in memory, with its unique, case-insensitive slug and titles */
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

    /** Run by {@link #getAll} after it has read the rows, as a change made while a query runs; or null */
    public Runnable whileLoading;

    @Override
    public List<Category> getAll() throws RepositoryException {
        this.getAllQueries++;
        List<Category> rows = super.getAll();
        Runnable during = this.whileLoading;
        if (during != null) {
            this.whileLoading = null;
            during.run();
        }
        return rows;
    }

    /** Like the unique keys on c_title_en, c_title_ru and c_slug, which compare without case */
    @Override
    public long add(Category category) throws RepositoryException {
        checkUniqueValuesFree(category);
        return super.add(category);
    }

    @Override
    public void update(Category category) throws RepositoryException {
        checkUniqueValuesFree(category);
        super.update(category);
    }

    private void checkUniqueValuesFree(Category category) throws DuplicateKeyException {
        checkFree(category, Category::getTitleEn, "c_title_en");
        checkFree(category, Category::getTitleRu, "c_title_ru");
        checkFree(category, Category::getSlug, "c_slug");
    }

    private void checkFree(Category category, Function<Category, String> column, String key)
            throws DuplicateKeyException {
        String value = column.apply(category);
        if (first(c -> c.getId() != category.getId() && column.apply(c).equalsIgnoreCase(value)).isPresent()) {
            throw new DuplicateKeyException("Duplicate entry '" + value + "' for key 'category." + key + "'");
        }
    }

    /** Without case, as MySQL compares in the schema's collation */
    @Override
    public Optional<Category> getBySlug(String slug) throws CategoryRepositoryException {
        return first(c -> c.getSlug().equalsIgnoreCase(slug));
    }

    @Override
    public Optional<Category> getByTitleEn(String title) throws CategoryRepositoryException {
        return first(c -> c.getTitleEn().equalsIgnoreCase(title));
    }

    @Override
    public Optional<Category> getByTitleRu(String title) throws CategoryRepositoryException {
        return first(c -> c.getTitleRu().equalsIgnoreCase(title));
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


    /** Counts the calls of {@link #getWithPostCounts}, for tests of how many queries a page costs */
    public int countQueries;

    /** As the SQL's inner join and GROUP BY: the categories with posts visible at liveAt, in id order */
    @Override
    public List<CategoryCount> getWithPostCounts(Timestamp liveAt) throws CategoryRepositoryException {
        this.countQueries++;
        List<CategoryCount> counts = new ArrayList<>();
        for (Category category : rows()) {
            long posts = this.posts.rows().stream().filter(p -> p.getCategoryId() == category.getId()
                    && p.isPublished() && !p.getPublishedAt().after(liveAt)).count();
            if (posts > 0) {
                CategoryCount count = new CategoryCount();
                count.setId(category.getId());
                count.setTitleEn(category.getTitleEn());
                count.setTitleRu(category.getTitleRu());
                count.setSlug(category.getSlug());
                count.setPosts(posts);
                counts.add(count);
            }
        }
        return counts;
    }

}

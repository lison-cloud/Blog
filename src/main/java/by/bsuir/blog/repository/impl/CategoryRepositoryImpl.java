package by.bsuir.blog.repository.impl;

import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

import by.bsuir.blog.dto.Category;
import by.bsuir.blog.dto.CategoryCount;
import by.bsuir.blog.mapper.CriteriaBuilder;
import by.bsuir.blog.mapper.CriteriaSelect;
import by.bsuir.blog.mapper.EntityManager;
import by.bsuir.blog.mapper.Metadata;
import by.bsuir.blog.mapper.Table;
import by.bsuir.blog.mapper.exception.MapperException;
import by.bsuir.blog.mapper.util.QueryUtils;
import by.bsuir.blog.metadata.BlogMetadata;
import by.bsuir.blog.repository.AbstractBaseRepository;
import by.bsuir.blog.repository.CategoryRepository;
import by.bsuir.blog.repository.exception.CategoryRepositoryException;

public class CategoryRepositoryImpl
        extends AbstractBaseRepository<Category>
        implements CategoryRepository {

    private final Table countTable;

    public CategoryRepositoryImpl(EntityManager entityManager, Metadata metadata) {
        super(entityManager, metadata, Category.class);
        this.countTable = metadata.entityTable(CategoryCount.class);
    }

    @Override
    public List<CategoryCount> getWithPostCounts(Timestamp liveAt) throws CategoryRepositoryException {
        // an inner join: a category without visible posts has no row
        try {
            return this.entityManager.<CategoryCount>createQuery("SELECT " + QueryUtils.cols(this.table)
                    + ", COUNT(*) AS posts FROM category JOIN post ON p_c_id = c_id"
                    + " WHERE p_published = 1 AND p_publishedAt <= ?"
                    + " GROUP BY c_id, c_title_en, c_title_ru, c_slug ORDER BY c_id;", liveAt, this.countTable)
                    .getResultList();
        } catch (MapperException e) {
            throw new CategoryRepositoryException(e);
        }
    }

    @Override
    public Optional<Category> getBySlug(String slug) throws CategoryRepositoryException {
        return this.getBy(BlogMetadata.C_SLUG, slug);
    }

    @Override
    public Optional<Category> getByTitleEn(String title) throws CategoryRepositoryException {
        return this.getBy(BlogMetadata.C_TITLE_EN, title);
    }

    @Override
    public Optional<Category> getByTitleRu(String title) throws CategoryRepositoryException {
        return this.getBy(BlogMetadata.C_TITLE_RU, title);
    }

    /** The category whose value in this unique column equals {@code value} (in the column's collation) */
    private Optional<Category> getBy(String column, String value) throws CategoryRepositoryException {
        CriteriaBuilder cb = this.entityManager.criteriaBuilder();
        CriteriaSelect<Category> cs = cb.createSelect(this.table);
        try {
            return Optional.ofNullable(
                    this.entityManager.createQuery(cs.select(cs.where(cb.equal(this.table.getColumn(column), value))))
                            .getSingleResult());
        } catch (MapperException e) {
            throw new CategoryRepositoryException(e);
        }
    }

}

package by.bsuir.blog.repository.impl;

import java.util.Optional;

import by.bsuir.blog.dto.Category;
import by.bsuir.blog.mapper.CriteriaBuilder;
import by.bsuir.blog.mapper.CriteriaSelect;
import by.bsuir.blog.mapper.EntityManager;
import by.bsuir.blog.mapper.Metadata;
import by.bsuir.blog.mapper.exception.MapperException;
import by.bsuir.blog.metadata.BlogMetadata;
import by.bsuir.blog.repository.AbstractBaseRepository;
import by.bsuir.blog.repository.CategoryRepository;
import by.bsuir.blog.repository.exception.CategoryRepositoryException;

public class CategoryRepositoryImpl
        extends AbstractBaseRepository<Category>
        implements CategoryRepository {

    public CategoryRepositoryImpl(EntityManager entityManager, Metadata metadata) {
        super(entityManager, metadata, Category.class);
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

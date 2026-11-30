package by.bsuir.blog.repository.impl;

import java.util.Optional;

import by.bsuir.blog.dto.Category;
import by.bsuir.blog.mapper.CriteriaBuilder;
import by.bsuir.blog.mapper.CriteriaSelect;
import by.bsuir.blog.mapper.EntityManager;
import by.bsuir.blog.mapper.Metadata;
import by.bsuir.blog.mapper.exception.MapperException;
import by.bsuir.blog.mapper.util.QueryUtils;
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
        CriteriaBuilder cb = this.entityManager.criteriaBuilder();
        CriteriaSelect<Category> cs = cb.createSelect(this.table);
        try {
            return Optional.ofNullable(
                    this.entityManager.createQuery(cs.select(cs.where(cb.equal(this.table.getColumn(BlogMetadata.C_SLUG), slug))))
                            .getSingleResult());
        } catch (MapperException e) {
            throw new CategoryRepositoryException(e);
        }
    }

    @Override
    public Optional<Category> getByTitle(String title) throws CategoryRepositoryException {
        try {
            return Optional.ofNullable(this.entityManager.<Category>createQuery("SELECT "
                    + QueryUtils.cols(this.table) + " FROM category WHERE c_title = ? ORDER BY c_id LIMIT 1;", title,
                    this.table).getSingleResult());
        } catch (MapperException e) {
            throw new CategoryRepositoryException(e);
        }
    }

}

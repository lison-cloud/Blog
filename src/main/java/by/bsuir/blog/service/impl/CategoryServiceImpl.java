package by.bsuir.blog.service.impl;

import java.util.List;
import java.util.Optional;

import by.bsuir.blog.dto.Category;
import by.bsuir.blog.repository.CategoryRepository;
import by.bsuir.blog.repository.exception.DuplicateKeyException;
import by.bsuir.blog.repository.exception.RepositoryException;
import by.bsuir.blog.service.CategoryService;
import by.bsuir.blog.service.exception.CategoryServiceException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.service.util.ValidationUtil;

public class CategoryServiceImpl
        implements CategoryService {

    private final CategoryRepository categoryRepository;

    public CategoryServiceImpl(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    @Override
    public List<Category> getAll() throws CategoryServiceException {
        try {
            return this.categoryRepository.getAll();
        } catch (RepositoryException e) {
            throw new CategoryServiceException(e);
        }
    }

    /** @throws ValidationException also if another category has the slug */
    @Override
    public void save(Category category) throws ValidationException, CategoryServiceException {
        ValidationUtil.isPresented(category);
        try {
            category.setId(this.categoryRepository.add(category));
        } catch (DuplicateKeyException e) {
            throw new ValidationException("category slug is taken", e);
        } catch (RepositoryException e) {
            throw new CategoryServiceException(e);
        }
    }

    /** @throws ValidationException also if another category has the slug */
    @Override
    public void update(Category category) throws ValidationException, CategoryServiceException {
        ValidationUtil.isPresented(category);
        try {
            this.categoryRepository.update(category);
        } catch (DuplicateKeyException e) {
            throw new ValidationException("category slug is taken", e);
        } catch (RepositoryException e) {
            throw new CategoryServiceException(e);
        }
    }

    @Override
    public void delete(long categoryId) throws ValidationException, CategoryServiceException {
        ValidationUtil.isZeroOrLess(categoryId);
        try {
            this.categoryRepository.removeById(categoryId);
        } catch (RepositoryException e) {
            throw new CategoryServiceException(e);
        }
    }

    @Override
    public Optional<Category> get(long categoryId) throws ValidationException, CategoryServiceException {
        ValidationUtil.isZeroOrLess(categoryId);
        try {
            return this.categoryRepository.find(categoryId);
        } catch (RepositoryException e) {
            throw new CategoryServiceException(e);
        }
    }

    @Override
    public Optional<Category> getBySlug(String slug) throws ValidationException, CategoryServiceException {
        ValidationUtil.isZeroLength(slug);
        try {
            return this.categoryRepository.getBySlug(slug);
        } catch (RepositoryException e) {
            throw new CategoryServiceException(e);
        }
    }

}

package by.bsuir.blog.service.impl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;


import by.bsuir.blog.dto.Category;
import by.bsuir.blog.repository.CategoryRepository;
import by.bsuir.blog.repository.exception.DuplicateKeyException;
import by.bsuir.blog.repository.exception.RepositoryException;
import by.bsuir.blog.service.CategoryService;
import by.bsuir.blog.service.exception.CategoryServiceException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.service.util.ValidationUtil;

/**
 * The categories, with {@link #getAll} cached in memory: the navbar shows them on every page, and they
 * change only through this service (the admin area). Every change through this service invalidates
 * the cache after it is written, so the next page shows it. A change made in the database by hand, or
 * by another instance of the application, is not seen until this instance's next change or restart.
 */
public class CategoryServiceImpl
        implements CategoryService {

    private final CategoryRepository categoryRepository;

    /** Raised by every change; a cached list is used only while it was loaded under the current value */
    private final AtomicLong version = new AtomicLong();
    private volatile Cached cache;

    /** The categories as loaded while {@link #version} had the value {@code version} */
    private static final class Cached {
        final long version;
        final List<Category> categories;

        Cached(long version, List<Category> categories) {
            this.version = version;
            this.categories = categories;
        }
    }

    public CategoryServiceImpl(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    /**
     * Every category, in id order (the order they were created), from the cache when no change has
     * been made since it was loaded. The list cannot be changed; callers must not change its
     * categories either.
     */
    @Override
    public List<Category> getAll() throws CategoryServiceException {
        // read the version before loading: a change made while loading raises it, so what was loaded
        // is never used after that change
        long current = this.version.get();
        Cached cached = this.cache;
        if (cached != null && cached.version == current) {
            return cached.categories;
        }
        List<Category> categories;
        try {
            categories = new ArrayList<>(this.categoryRepository.getAll());
        } catch (RepositoryException e) {
            throw new CategoryServiceException(e);
        }
        categories.sort(Comparator.comparingLong(Category::getId));
        List<Category> loaded = Collections.unmodifiableList(categories);
        this.cache = new Cached(current, loaded);
        return loaded;
    }

    /** Makes the next {@link #getAll} read the database; called after every change, also a failed one */
    private void invalidate() {
        this.version.incrementAndGet();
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
        } finally {
            this.invalidate();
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
        } finally {
            this.invalidate();
        }
    }

    @Override
    public void delete(long categoryId) throws ValidationException, CategoryServiceException {
        ValidationUtil.isZeroOrLess(categoryId);
        try {
            this.categoryRepository.removeById(categoryId);
        } catch (RepositoryException e) {
            throw new CategoryServiceException(e);
        } finally {
            this.invalidate();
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

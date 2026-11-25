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
import by.bsuir.blog.repository.exception.RowInUseException;
import by.bsuir.blog.service.CategoryService;
import by.bsuir.blog.service.exception.CategoryInUseException;
import by.bsuir.blog.service.exception.CategoryServiceException;
import by.bsuir.blog.service.exception.TitleTakenException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.service.util.SlugUtil;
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
        } catch (RowInUseException e) {
            // the foreign key from post refuses it: no check before, so no post can slip in between
            throw new CategoryInUseException("category " + categoryId + " is used by posts", e);
        } catch (RepositoryException e) {
            throw new CategoryServiceException(e);
        } finally {
            this.invalidate();
        }
    }

    @Override
    public Category create(String title) throws ValidationException, CategoryServiceException {
        String trimmed = validTitle(title);
        Category category = new Category();
        category.setTitle(trimmed);
        try {
            this.checkTitleFree(trimmed, 0);
            String base = SlugUtil.slugOf(trimmed, SLUG_FALLBACK);
            String slug = base;
            for (int n = 2; this.categoryRepository.getBySlug(slug).isPresent(); n++) {
                slug = SlugUtil.withSuffix(base, n);
            }
            category.setSlug(slug);
            category.setId(this.categoryRepository.add(category));
        } catch (DuplicateKeyException e) {
            // another admin took the slug between the lookup and the insert
            throw new ValidationException("category slug is taken", e);
        } catch (RepositoryException e) {
            throw new CategoryServiceException(e);
        } finally {
            this.invalidate();
        }
        return category;
    }

    @Override
    public boolean rename(long categoryId, String title) throws ValidationException, CategoryServiceException {
        ValidationUtil.isZeroOrLess(categoryId);
        String trimmed = validTitle(title);
        try {
            // load, modify, save: the slug stays
            Optional<Category> stored = this.categoryRepository.find(categoryId);
            if (!stored.isPresent()) {
                return false;
            }
            this.checkTitleFree(trimmed, categoryId);
            stored.get().setTitle(trimmed);
            this.categoryRepository.update(stored.get());
            return true;
        } catch (RepositoryException e) {
            throw new CategoryServiceException(e);
        } finally {
            this.invalidate();
        }
    }

    /** The slug of a category whose title has nothing that can be spelt in ASCII */
    private static final String SLUG_FALLBACK = "category";

    private static String validTitle(String title) throws ValidationException {
        ValidationUtil.isNotBlank(title);
        String trimmed = title.trim();
        if (trimmed.codePointCount(0, trimmed.length()) > MAX_TITLE_LENGTH) {
            throw new ValidationException("category title longer than " + MAX_TITLE_LENGTH);
        }
        return trimmed;
    }

    /** Refuses a title another category than {@code ownId} (0 for none) has; MySQL compares without case */
    private void checkTitleFree(String title, long ownId) throws TitleTakenException, RepositoryException {
        Optional<Category> holder = this.categoryRepository.getByTitle(title);
        if (holder.isPresent() && holder.get().getId() != ownId) {
            throw new TitleTakenException("category title is taken");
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

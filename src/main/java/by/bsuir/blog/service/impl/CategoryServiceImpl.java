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
import by.bsuir.blog.service.exception.CategoryTitleTakenException;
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
    public Category create(String titleEn, String titleRu) throws ValidationException, CategoryServiceException {
        Category category = new Category();
        category.setTitleEn(validTitle(titleEn));
        category.setTitleRu(validTitle(titleRu));
        try {
            this.checkTitlesFree(category, 0);
            String base = SlugUtil.slugOf(category.getTitleEn(), SLUG_FALLBACK);
            String slug = base;
            for (int n = 2; this.categoryRepository.getBySlug(slug).isPresent(); n++) {
                slug = SlugUtil.withSuffix(base, n);
            }
            category.setSlug(slug);
            category.setId(this.categoryRepository.add(category));
        } catch (DuplicateKeyException e) {
            // another admin took a title or the slug between the lookup and the insert: say which
            throw this.taken(category, 0, e);
        } catch (RepositoryException e) {
            throw new CategoryServiceException(e);
        } finally {
            this.invalidate();
        }
        return category;
    }

    @Override
    public boolean rename(long categoryId, String titleEn, String titleRu)
            throws ValidationException, CategoryServiceException {
        ValidationUtil.isZeroOrLess(categoryId);
        Category given = new Category();
        given.setTitleEn(validTitle(titleEn));
        given.setTitleRu(validTitle(titleRu));
        try {
            // load, modify, save: the slug stays
            Optional<Category> stored = this.categoryRepository.find(categoryId);
            if (!stored.isPresent()) {
                return false;
            }
            this.checkTitlesFree(given, categoryId);
            stored.get().setTitleEn(given.getTitleEn());
            stored.get().setTitleRu(given.getTitleRu());
            this.categoryRepository.update(stored.get());
            return true;
        } catch (DuplicateKeyException e) {
            throw this.taken(given, categoryId, e);
        } catch (RepositoryException e) {
            throw new CategoryServiceException(e);
        } finally {
            this.invalidate();
        }
    }

    /** The slug of a category whose English title has nothing that can be spelt in ASCII */
    private static final String SLUG_FALLBACK = "category";

    private static String validTitle(String title) throws ValidationException {
        ValidationUtil.isNotBlank(title);
        String trimmed = title.trim();
        if (trimmed.codePointCount(0, trimmed.length()) > MAX_TITLE_LENGTH) {
            throw new ValidationException("category title longer than " + MAX_TITLE_LENGTH);
        }
        return trimmed;
    }

    /**
     * Refuses titles another category than {@code ownId} (0 for none) has; MySQL compares without case.
     * The unique keys refuse them too, so a change made between this check and the write is still
     * refused ({@link #taken}).
     */
    private void checkTitlesFree(Category titles, long ownId) throws ValidationException, RepositoryException {
        Optional<Category> holder = this.categoryRepository.getByTitleEn(titles.getTitleEn());
        if (holder.isPresent() && holder.get().getId() != ownId) {
            throw new CategoryTitleTakenException(titles.getTitleEn());
        }
        holder = this.categoryRepository.getByTitleRu(titles.getTitleRu());
        if (holder.isPresent() && holder.get().getId() != ownId) {
            throw new CategoryTitleTakenException(titles.getTitleRu());
        }
    }

    /**
     * What a unique key's refusal means: the title another category took since the check, if one is
     * taken now, else the slug
     */
    private ValidationException taken(Category titles, long ownId, DuplicateKeyException e)
            throws CategoryServiceException {
        try {
            this.checkTitlesFree(titles, ownId);
        } catch (ValidationException taken) {
            return taken;
        } catch (RepositoryException again) {
            throw new CategoryServiceException(again);
        }
        return new ValidationException("category slug is taken", e);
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

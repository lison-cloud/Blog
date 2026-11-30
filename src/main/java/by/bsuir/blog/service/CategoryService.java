package by.bsuir.blog.service;

import java.util.List;
import java.util.Optional;

import by.bsuir.blog.dto.Category;
import by.bsuir.blog.service.exception.CategoryInUseException;
import by.bsuir.blog.service.exception.CategoryServiceException;
import by.bsuir.blog.service.exception.CategoryTitleTakenException;
import by.bsuir.blog.service.exception.ValidationException;

public interface CategoryService {
    List<Category> getAll() throws CategoryServiceException;

    Optional<Category> get(long categoryId) throws ValidationException, CategoryServiceException;

    Optional<Category> getBySlug(String slug) throws ValidationException, CategoryServiceException;

    /**
     * Deletes the category.
     *
     * @throws CategoryInUseException
     *             if posts use it; nothing is deleted then
     */
    void delete(long categoryId) throws ValidationException, CategoryServiceException;

    /** The longest category title, in either language: c_title_en and c_title_ru are VARCHAR(75) */
    int MAX_TITLE_LENGTH = 75;

    /**
     * Creates a category with this English and this Russian title (each trimmed). Its slug, which its
     * address uses, is made from the English title by {@code SlugUtil} ("category" if nothing in it can
     * be spelt in ASCII) and numbered -2, -3, ... while another category has it.
     *
     * @return the new category, with its id and slug
     * @throws CategoryTitleTakenException
     *             if another category has the English title or the Russian one (compared without case)
     * @throws ValidationException
     *             if a title is blank or longer than {@link #MAX_TITLE_LENGTH}
     */
    Category create(String titleEn, String titleRu) throws ValidationException, CategoryServiceException;

    /**
     * Gives the category these titles (trimmed), so either or both can change; its slug, and so its
     * address, stays.
     *
     * @return false, and nothing changed, if there is no category with the id
     * @throws CategoryTitleTakenException
     *             if another category has one of the titles
     * @throws ValidationException
     *             if a title is blank or too long
     */
    boolean rename(long categoryId, String titleEn, String titleRu)
            throws ValidationException, CategoryServiceException;
}

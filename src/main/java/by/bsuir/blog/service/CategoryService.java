package by.bsuir.blog.service;

import java.util.List;
import java.util.Optional;

import by.bsuir.blog.dto.Category;
import by.bsuir.blog.service.exception.CategoryInUseException;
import by.bsuir.blog.service.exception.CategoryServiceException;
import by.bsuir.blog.service.exception.TitleTakenException;
import by.bsuir.blog.service.exception.ValidationException;

public interface CategoryService {
    List<Category> getAll() throws CategoryServiceException;

    Optional<Category> get(long categoryId) throws ValidationException, CategoryServiceException;

    Optional<Category> getBySlug(String slug) throws ValidationException, CategoryServiceException;

    void save(Category category) throws ValidationException, CategoryServiceException;

    void update(Category category) throws ValidationException, CategoryServiceException;

    /**
     * Deletes the category.
     *
     * @throws CategoryInUseException
     *             if posts use it; nothing is deleted then
     */
    void delete(long categoryId) throws ValidationException, CategoryServiceException;

    /** The longest category title: c_title is VARCHAR(75) */
    int MAX_TITLE_LENGTH = 75;

    /**
     * Creates a category with this title (trimmed). Its slug, which its address uses, is made from the
     * title by {@code SlugUtil} ("category" if nothing in it can be spelt in ASCII) and numbered -2,
     * -3, ... while another category has it.
     *
     * @return the new category, with its id and slug
     * @throws TitleTakenException
     *             if another category has the title (compared without case)
     * @throws ValidationException
     *             if the title is blank or longer than {@link #MAX_TITLE_LENGTH}
     */
    Category create(String title) throws ValidationException, CategoryServiceException;

    /**
     * Gives the category another title (trimmed); its slug, and so its address, stays.
     *
     * @return false, and nothing changed, if there is no category with the id
     * @throws TitleTakenException
     *             if another category has the title
     * @throws ValidationException
     *             if the title is blank or too long
     */
    boolean rename(long categoryId, String title) throws ValidationException, CategoryServiceException;
}

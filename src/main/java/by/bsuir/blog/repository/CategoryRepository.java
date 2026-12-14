package by.bsuir.blog.repository;

import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

import by.bsuir.blog.dto.Category;
import by.bsuir.blog.dto.CategoryCount;
import by.bsuir.blog.repository.exception.CategoryRepositoryException;

public interface CategoryRepository
    extends BaseRepository<Category> {
    
    Optional<Category> getBySlug(String slug) throws CategoryRepositoryException;

    /**
     * Every category that has posts the public sees at {@code liveAt} (published and dated then or
     * earlier), with their number, in id order, in one query; categories without such posts are left
     * out
     */
    List<CategoryCount> getWithPostCounts(Timestamp liveAt) throws CategoryRepositoryException;

    /** The category with this English title, compared without case (c_title_en is unique) */
    Optional<Category> getByTitleEn(String title) throws CategoryRepositoryException;

    /** The category with this Russian title, compared without case (c_title_ru is unique) */
    Optional<Category> getByTitleRu(String title) throws CategoryRepositoryException;
}

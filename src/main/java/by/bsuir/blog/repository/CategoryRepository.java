package by.bsuir.blog.repository;

import java.util.Optional;

import by.bsuir.blog.dto.Category;
import by.bsuir.blog.repository.exception.CategoryRepositoryException;

public interface CategoryRepository
    extends BaseRepository<Category> {
    
    Optional<Category> getBySlug(String slug) throws CategoryRepositoryException;

    /** The category with this English title, compared without case (c_title_en is unique) */
    Optional<Category> getByTitleEn(String title) throws CategoryRepositoryException;

    /** The category with this Russian title, compared without case (c_title_ru is unique) */
    Optional<Category> getByTitleRu(String title) throws CategoryRepositoryException;
}

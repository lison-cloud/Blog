package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Category;
import by.bsuir.blog.service.CategoryService;
import by.bsuir.blog.service.exception.CategoryInUseException;
import by.bsuir.blog.service.exception.CategoryServiceException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.view.Notice;

/**
 * Deletes a category (POST by an admin: {@code id}). One that posts use is refused with a notice
 * (the database's foreign key decides, so no post can be saved into it in between); an unknown one is
 * 404.
 */
public class DeleteCategoryAction
        implements Action {

    private final CategoryService categoryService;

    public DeleteCategoryAction(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        long id = Action.idParameter(request, ITEM_ID);
        if (id == 0) {
            return Action.notFound(response);
        }
        Optional<Category> category = Optional.empty();
        try {
            category = this.categoryService.get(id);
            if (!category.isPresent()) {
                return Action.notFound(response);
            }
            this.categoryService.delete(id);
            Notice.flash(request, Notice.success("blog.admin.categorydeleted", category.get().getTitleEn(),
                    category.get().getTitleRu()));
        } catch (CategoryInUseException e) {
            Notice.flash(request, Notice.failure("blog.admin.categoryinuse", category.get().getTitleEn(),
                    category.get().getTitleRu()));
        } catch (ValidationException | CategoryServiceException e) {
            throw new ActionException(e);
        }
        return AdminCategoriesAction.PAGE;
    }
}

package by.bsuir.blog.action.impl;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Category;
import by.bsuir.blog.service.CategoryService;
import by.bsuir.blog.service.exception.CategoryServiceException;
import by.bsuir.blog.service.exception.TitleTakenException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.view.Notice;

/** Creates a category (POST by an admin: {@code title}); its slug is made from the title */
public class CreateCategoryAction
        implements Action {

    private final CategoryService categoryService;

    public CreateCategoryAction(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        String title = request.getParameter(TITLE_PARAM);
        try {
            Category category = this.categoryService.create(title);
            Notice.flash(request, Notice.success("blog.admin.categorycreated", category.getTitle(), category.getSlug()));
        } catch (TitleTakenException e) {
            Notice.flash(request, Notice.failure("blog.admin.categorytaken", title.trim()));
        } catch (ValidationException e) {
            Notice.flash(request, Notice.failure("blog.admin.categoryinvalid"));
        } catch (CategoryServiceException e) {
            throw new ActionException(e);
        }
        return AdminCategoriesAction.PAGE;
    }
}

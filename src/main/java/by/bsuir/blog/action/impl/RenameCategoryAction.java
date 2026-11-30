package by.bsuir.blog.action.impl;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.service.CategoryService;
import by.bsuir.blog.service.exception.CategoryServiceException;
import by.bsuir.blog.service.exception.TitleTakenException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.view.Notice;

/** Renames a category (POST by an admin: {@code id}, {@code title}); its slug stays; an unknown one is 404 */
public class RenameCategoryAction
        implements Action {

    private final CategoryService categoryService;

    public RenameCategoryAction(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        long id = Action.idParameter(request, ITEM_ID);
        if (id == 0) {
            return Action.notFound(response);
        }
        String title = request.getParameter(TITLE_PARAM);
        try {
            if (!this.categoryService.rename(id, title)) {
                return Action.notFound(response);
            }
            Notice.flash(request, Notice.success("blog.admin.categoryrenamed", title.trim()));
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

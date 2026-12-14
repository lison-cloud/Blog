package by.bsuir.blog.action.impl;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.service.CategoryService;
import by.bsuir.blog.service.exception.CategoryServiceException;
import by.bsuir.blog.view.Notice;

/**
 * The admin's page of categories (request attribute {@code categories}), with forms to create, rename
 * and delete them ({@link CreateCategoryAction}, {@link RenameCategoryAction},
 * {@link DeleteCategoryAction}), which come back here with a notice
 */
public class AdminCategoriesAction
        implements Action {

    static final ActionResult VIEW = ActionResult.forward("/WEB-INF/pages/adminCategories.jsp");
    /** Where the category actions go back to */
    static final ActionResult PAGE = ActionResult.redirect("/controller?action=adminCategories");

    private final CategoryService categoryService;

    public AdminCategoriesAction(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        try {
            request.setAttribute("categories", this.categoryService.getAll());
        } catch (CategoryServiceException e) {
            throw new ActionException(e);
        }
        Notice.take(request);
        return VIEW;
    }
}

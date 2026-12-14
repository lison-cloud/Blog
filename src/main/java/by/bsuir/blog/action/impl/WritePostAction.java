package by.bsuir.blog.action.impl;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.service.CategoryService;

/** Shows an empty post editor; the categories come from the database */
public class WritePostAction
        implements Action {

    private final CategoryService categoryService;

    public WritePostAction(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        return PostEditor.show(request, this.categoryService, null, null);
    }

}

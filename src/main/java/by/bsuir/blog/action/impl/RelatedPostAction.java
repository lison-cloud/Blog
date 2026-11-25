package by.bsuir.blog.action.impl;

import java.util.List;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.service.CategoryService;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.TagService;
import by.bsuir.blog.service.exception.ServiceException;
import by.bsuir.blog.service.exception.ValidationException;

public class RelatedPostAction
        implements Action {

    private final PostService postService;
    private final CategoryService categoryService;
    private final TagService tagService;

    public RelatedPostAction(PostService postService, CategoryService categoryService, TagService tagService) {
        this.postService = postService;
        this.categoryService = categoryService;
        this.tagService = tagService;
    }

    @Override
    public String execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {

        String categoryTitle = (String) request.getParameter(CATEGORY_SLUG);
        String tagTitle = (String) request.getParameter(TAG_TITLE);

        List<Post> posts;
        try {
            if (categoryTitle == null || categoryTitle.length() == 0) {
                if (!this.tagService.getByTitle(tagTitle).isPresent())
                    return Action.notFound(response);
                posts = this.postService.getTagPost(tagTitle);
            } else if (tagTitle == null || tagTitle.length() == 0) {
                if (!this.categoryService.getBySlug(categoryTitle).isPresent())
                    return Action.notFound(response);
                posts = this.postService.getCategoryPost(categoryTitle);
            } else {
                return Action.notFound(response);
            }
        } catch (ValidationException e) {
            return Action.notFound(response);
        } catch (ServiceException e) {
            throw new ActionException(e);
        }
        request.setAttribute("posts", posts);
        return "/WEB-INF/pages/main.jsp";
    }

}

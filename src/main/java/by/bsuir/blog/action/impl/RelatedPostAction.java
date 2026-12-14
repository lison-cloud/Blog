package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Category;
import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.dto.Tag;
import by.bsuir.blog.service.CategoryService;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.TagService;
import by.bsuir.blog.service.exception.ServiceException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.view.SidebarContent;

/**
 * A page of the published posts in a category ({@code category}, a slug) or with a tag ({@code tag}, a
 * title): an unknown category or tag, both or neither, and a page that does not exist are 404
 */
public class RelatedPostAction
        implements Action {

    /** The request attribute naming the listed category (a dto.Category) for main.jsp */
    static final String LIST_CATEGORY = "listCategory";

    /** The request attribute naming the listed tag (its stored title) for main.jsp */
    static final String LIST_TAG = "listTag";

    private final PostService postService;
    private final CategoryService categoryService;
    private final TagService tagService;
    private final SidebarContent sidebar;

    public RelatedPostAction(PostService postService, CategoryService categoryService, TagService tagService,
            SidebarContent sidebar) {
        this.postService = postService;
        this.categoryService = categoryService;
        this.tagService = tagService;
        this.sidebar = sidebar;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {

        String categoryTitle = (String) request.getParameter(CATEGORY_SLUG);
        String tagTitle = (String) request.getParameter(TAG_TITLE);

        int number = Action.pageParameter(request);
        String language = Action.languageParameter(request);
        Optional<Page<Post>> page;
        try {
            if (categoryTitle == null || categoryTitle.length() == 0) {
                Optional<Tag> tag = this.tagService.getByTitle(tagTitle);
                if (!tag.isPresent())
                    return Action.notFound(response);
                // the page's heading and title
                request.setAttribute(LIST_TAG, tag.get().getTitle());
                page = this.postService.getTagPost(tagTitle, language, number);
            } else if (tagTitle == null || tagTitle.length() == 0) {
                Optional<Category> category = this.categoryService.getBySlug(categoryTitle);
                if (!category.isPresent())
                    return Action.notFound(response);
                request.setAttribute(LIST_CATEGORY, category.get());
                page = this.postService.getCategoryPost(categoryTitle, language, number);
            } else {
                return Action.notFound(response);
            }
        } catch (ValidationException e) {
            return Action.notFound(response);
        } catch (ServiceException e) {
            throw new ActionException(e);
        }
        if (!page.isPresent()) {
            return Action.notFound(response);
        }
        PostList.show(request, page.get());
        this.sidebar.addTo(request);
        return ActionResult.forward("/WEB-INF/pages/main.jsp");
    }

}

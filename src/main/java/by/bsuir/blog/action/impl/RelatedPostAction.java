package by.bsuir.blog.action.impl;

import java.util.List;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.exception.PostServiceException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.service.impl.PostServiceImpl;

public class RelatedPostAction
        implements Action {

    private static Action instance;

    public static Action getInstance() {
        if (instance == null) {
            synchronized (RelatedPostAction.class) {
                if (instance == null) {
                    instance = new RelatedPostAction();
                }
            }
        }
        return instance;
    }

    private final PostService postService;

    private RelatedPostAction() {
        this.postService = PostServiceImpl.getInstance();
    }

    @Override
    public String execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {

        String categoryTitle = (String) request.getParameter(CATEGORY_SLUG);
        String tagTitle = (String) request.getParameter(TAG_TITLE);

        List<Post> posts;
        try {
            if (categoryTitle == null || categoryTitle.length() == 0) {
                posts = this.postService.getTagPost(tagTitle);
            } else if (tagTitle == null || tagTitle.length() == 0) {
                posts = this.postService.getCategoryPost(categoryTitle);
            } else {
                return "/WEB-INF/pages/main.jsp";
            }
        } catch (ValidationException e) {
            return "/WEB-INF/pages/main.jsp";
        } catch (PostServiceException e) {
            throw new ActionException(e);
        }
        request.setAttribute("posts", posts);
        return "/WEB-INF/pages/main.jsp";
    }

}

package by.bsuir.blog.action;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.exception.ActionException;

public interface Action {

    String EMAIL_PARAM = "email";
    String PASSWD_PARAM = "password";
    /** The login field of the sign-up form (the logged-in user is {@code SessionUser} in the session) */
    String LOGIN_PARAM = "login";
    String USER_LOGIN = "userLogin";
    String CATEGORY_SLUG = "category";
    String TAG_TITLE = "tag";
    String COMMENT_CONTENT = "comment-content";
    String POST_TITLE = "title";
    String POST_BODY = "content";
    String POST_CATEGORY = "category";
    String POST_TYPE = "type";
    String POST_TAG = "tag";
    String POST_SLUG = "slug";
    String SLUG_PARAM = "postSlug";

    String execute(HttpServletRequest request, HttpServletResponse response) throws ActionException;

    /**
     * The view for a request that names a post, user, category or tag that does not exist (or no
     * valid one at all). Sets status 404.
     */
    static String notFound(HttpServletResponse response) {
        response.setStatus(HttpServletResponse.SC_NOT_FOUND);
        return "/WEB-INF/pages/notFound.jsp";
    }
}

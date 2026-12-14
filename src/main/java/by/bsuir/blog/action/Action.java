package by.bsuir.blog.action;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Post;

public interface Action {

    String EMAIL_PARAM = "email";
    String PASSWD_PARAM = "password";
    /** The second copy of a new password, which must equal the first (sign-up, password change) */
    String PASSWD_REPEAT_PARAM = "passwordRepeat";
    /** The login field of the sign-up form (the logged-in user is {@code SessionUser} in the session) */
    String LOGIN_PARAM = "login";
    String USER_LOGIN = "userLogin";
    /** The name and surname fields of the settings page */
    String NAME_PARAM = "name";
    String SURNAME_PARAM = "surname";
    /** The member's bio, a few lines of plain text (the settings' profile form) */
    String BIO_PARAM = "bio";
    String CATEGORY_SLUG = "category";
    String TAG_TITLE = "tag";
    String COMMENT_CONTENT = "comment-content";
    String POST_TITLE = "title";
    String POST_BODY = "content";
    String POST_CATEGORY = "category";
    String POST_TYPE = "type";
    String POST_TAG = "tag";
    /** The language a post is written in, the editor's select: en or ru (not "language", LocaleFilter's) */
    String POST_LANGUAGE = "postLanguage";
    /** The editor's publication date and time, in UTC, as an HTML datetime-local field sends it */
    String POST_PUBLISHED_AT = "publishedAt";
    String SLUG_PARAM = "postSlug";
    String POST_ID = "postId";
    String COMMENT_ID = "commentId";
    /** The id of the user an admin action is about */
    String USER_ID = "userId";
    /** The id of the category or tag an admin action is about */
    String ITEM_ID = "id";
    /** The new title of a tag (admin area) */
    String TITLE_PARAM = "title";
    /** The English and the Russian title of a category (admin area) */
    String TITLE_EN_PARAM = "titleEn";
    String TITLE_RU_PARAM = "titleRu";
    /** The role an admin gives a user: user, writer or admin */
    String ROLE_PARAM = "role";
    /** The page to come back to after logging in, on the log-in link (checked by {@code AccessControl.safeTarget}) */
    String TARGET_PARAM = "target";
    /** The text to search for, from the navbar's search box */
    String SEARCH_TEXT = "q";
    /** The number of the page of a post list, from 1 ({@link #pageParameter}) */
    String PAGE_PARAM = "page";
    /**
     * The language filter of the reading lists and the RSS feed (S9): {@code en} or {@code ru} lists
     * only the posts written in it ({@link #languageParameter})
     */
    String LANGUAGE_FILTER = "lang";
    /** The archive's year and month (1 to 12) */
    String YEAR_PARAM = "year";
    String MONTH_PARAM = "month";

    /**
     * Runs the action and says what the controller does next: forward to a view, redirect to a page
     * of the application (after a change: post/redirect/get), or nothing, if the action has written
     * the response itself
     */
    ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException;

    /**
     * The view for a request that names a post, user, category or tag that does not exist (or no
     * valid one at all). Sets status 404.
     */
    static ActionResult notFound(HttpServletResponse response) {
        response.setStatus(HttpServletResponse.SC_NOT_FOUND);
        return ActionResult.forward("/WEB-INF/pages/notFound.jsp");
    }

    /**
     * The view for a logged-in user who asks to change content they may not change, such as another
     * member's post or comment (the access rule lets them run the action; the action finds that the
     * content is not theirs). Sets status 403.
     */
    static ActionResult forbidden(HttpServletResponse response) {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        return ActionResult.forward("/WEB-INF/pages/forbidden.jsp");
    }

    /** The positive id in the parameter; 0 if it is missing or not a number */
    static long idParameter(HttpServletRequest request, String name) {
        String value = request.getParameter(name);
        try {
            long id = value == null ? 0 : Long.parseLong(value.trim());
            return id > 0 ? id : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * The language in {@link #LANGUAGE_FILTER} if it is a post's language ({@code en} or {@code ru}),
     * else null: every language, also for a value that is none (the filter's own links never make one)
     */
    static String languageParameter(HttpServletRequest request) {
        String value = request.getParameter(LANGUAGE_FILTER);
        return Post.isLanguage(value) ? value : null;
    }

    /**
     * The page number in {@link #PAGE_PARAM}: 1 if the parameter is missing or empty (the first page
     * has no number in its address), 0 if it is not a positive number, which the list actions answer
     * with {@link #notFound} like a page past the last
     */
    static int pageParameter(HttpServletRequest request) {
        String value = request.getParameter(PAGE_PARAM);
        if (value == null || value.trim().isEmpty()) {
            return 1;
        }
        try {
            int page = Integer.parseInt(value.trim());
            return page > 0 ? page : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}

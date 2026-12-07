package by.bsuir.blog.action.impl;

import jakarta.servlet.http.HttpServletRequest;

import by.bsuir.blog.action.Action;

import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.Post;

/** What the actions that show a page of posts give the views (post.jspf and pagination.jspf) */
final class PostList {

    /** The request attribute that says the list shows its pinned posts first (the feed), so post.jspf marks them */
    static final String PINNED_FIRST = "pinnedFirst";

    private PostList() {
    }

    /** The request attribute with the list's language filter, en or ru (absent for every language) */
    static final String LANGUAGE_FILTER = "languageFilter";

    /**
     * Sets {@code posts} (the page's posts), {@code postPage} (the page, for the newer and older links)
     * and {@code languageFilter} (the language the list is limited to, for the filter's links:
     * {@code Action.languageParameter})
     */
    static void show(HttpServletRequest request, Page<Post> page) {
        request.setAttribute("posts", page.getItems());
        request.setAttribute("postPage", page);
        request.setAttribute(LANGUAGE_FILTER, Action.languageParameter(request));
    }
}

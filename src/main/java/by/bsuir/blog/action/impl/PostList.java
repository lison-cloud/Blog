package by.bsuir.blog.action.impl;

import jakarta.servlet.http.HttpServletRequest;

import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.Post;

/** What the actions that show a page of posts give the views (post.jspf and pagination.jspf) */
final class PostList {

    private PostList() {
    }

    /** Sets {@code posts} (the page's posts) and {@code postPage} (the page, for the newer and older links) */
    static void show(HttpServletRequest request, Page<Post> page) {
        request.setAttribute("posts", page.getItems());
        request.setAttribute("postPage", page);
    }
}

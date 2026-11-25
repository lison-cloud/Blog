package by.bsuir.blog.action.impl;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import javax.servlet.http.HttpServletRequest;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Category;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.service.CategoryService;
import by.bsuir.blog.service.exception.CategoryServiceException;
import by.bsuir.blog.service.exception.ValidationException;

/**
 * What the actions around the post editor ({@code postWrite.jsp}) share: reading the form, showing
 * the editor, and the page to go to after saving. The editor writes a new post when the request
 * attribute {@code post} has no id, and edits that post otherwise.
 */
final class PostEditor {

    static final String VIEW = "/WEB-INF/pages/postWrite.jsp";

    /** The value of the form's type select for a published post; anything else is a draft */
    private static final String PUBLISH = "publish";

    private PostEditor() {
    }

    /**
     * The post as the form describes it: title (without surrounding spaces), content, published
     * flag, tags (separated by whitespace) and the category named by its slug, null if there is no
     * such category. Id, slug and author are left to the caller.
     */
    static Post read(HttpServletRequest request, CategoryService categoryService) throws ActionException {
        String title = request.getParameter(Action.POST_TITLE);
        String tags = request.getParameter(Action.POST_TAG);

        Post post = new Post();
        post.setTitle(title == null ? null : title.trim());
        post.setContent(request.getParameter(Action.POST_BODY));
        post.setPublished(PUBLISH.equals(request.getParameter(Action.POST_TYPE)));
        List<String> tagList = new ArrayList<>();
        for (String tag : (tags == null ? "" : tags).trim().split("\\s+")) {
            if (!tag.isEmpty()) {
                tagList.add(tag);
            }
        }
        post.setTags(tagList);
        post.setCategory(category(request.getParameter(Action.POST_CATEGORY), categoryService).orElse(null));
        return post;
    }

    private static Optional<Category> category(String slug, CategoryService categoryService) throws ActionException {
        if (slug == null || slug.isEmpty()) {
            return Optional.empty();
        }
        try {
            return categoryService.getBySlug(slug);
        } catch (ValidationException e) {
            return Optional.empty();
        } catch (CategoryServiceException e) {
            throw new ActionException(e);
        }
    }

    /**
     * The editor showing this post (null: an empty editor) with the categories from the database
     * and, if {@code failureKey} is not null, that message above the form
     */
    static String show(HttpServletRequest request, CategoryService categoryService, Post post, String failureKey)
            throws ActionException {
        try {
            request.setAttribute("categories", categoryService.getAll());
        } catch (CategoryServiceException e) {
            throw new ActionException(e);
        }
        if (post != null) {
            request.setAttribute("post", post);
            request.setAttribute("postTags", post.getTags() == null ? "" : String.join(" ", post.getTags()));
        }
        if (failureKey != null) {
            request.setAttribute("write_failure", true);
            request.setAttribute("failure_message", failureKey);
        }
        return VIEW;
    }

    /**
     * Where to go after saving: a published post is shown, a draft (which only its author can find)
     * is shown in the author's list of posts
     */
    static String afterSave(Post post, String authorLogin) {
        if (post.isPublished()) {
            return "/blog/controller?action=postDetail&" + Action.SLUG_PARAM + "=" + encode(post.getSlug());
        }
        return "/blog/controller?action=userPost&" + Action.USER_LOGIN + "=" + encode(authorLogin);
    }

    /** A query-string value; a login may hold any character */
    static String encode(String value) {
        try {
            return URLEncoder.encode(value, StandardCharsets.UTF_8.name());
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

}

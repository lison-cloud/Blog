package by.bsuir.blog.action.impl;

import java.io.IOException;
import java.util.Collections;
import java.util.Locale;
import java.util.Optional;
import java.util.ResourceBundle;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Page;
import by.bsuir.blog.dto.Post;
import by.bsuir.blog.routing.Routes;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.exception.PostServiceException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.view.RssFeed;
import by.bsuir.blog.view.SiteUrl;
import by.bsuir.blog.view.ViewSession;

/**
 * The RSS 2.0 feed of the newest published posts (the first page of the feed; scheduled posts and
 * drafts never appear), as {@code application/rss+xml} in UTF-8. Written by the action itself, not a
 * JSP, so that nothing comes before the XML declaration. Links are absolute, built from the request
 * ({@link SiteUrl}). The channel's title and description are in the session's language.
 */
public class RssAction
        implements Action {

    static final String CONTENT_TYPE = "application/rss+xml; charset=UTF-8";

    private final PostService postService;

    public RssAction(PostService postService) {
        this.postService = postService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        // ?lang=ru: only the posts in Russian, in a channel in Russian (S9)
        String filter = Action.languageParameter(request);
        Optional<Page<Post>> page;
        try {
            page = this.postService.getLatestPost(filter, 1);
        } catch (ValidationException | PostServiceException e) {
            throw new ActionException("Can't get posts", e);
        }
        // a feed reader has no session, and the feed does not create one
        String language = filter != null ? filter : ViewSession.language(request);
        ResourceBundle messages = ResourceBundle.getBundle("Blog-messages", new Locale(language));
        String xml = RssFeed.of(SiteUrl.base(request), Routes.feed(filter), messages.getString("blog.name"),
                messages.getString("blog.rssdescription"), language, messages.getString("blog.rss.copyright"),
                // page 1 always exists; should the service ever say otherwise, the feed is empty, not a 500
                page.map(Page::getItems).orElse(Collections.<Post>emptyList()));

        response.setContentType(CONTENT_TYPE);
        try {
            response.getWriter().write(xml);
        } catch (IOException e) {
            throw new ActionException("Can't write the feed", e);
        }
        return ActionResult.written();
    }
}

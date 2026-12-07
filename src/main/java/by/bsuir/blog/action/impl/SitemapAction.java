package by.bsuir.blog.action.impl;

import java.io.IOException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.exception.PostServiceException;
import by.bsuir.blog.view.SiteUrl;
import by.bsuir.blog.view.SitemapXml;

/**
 * The sitemap ({@code /sitemap.xml}) of the reading pages the public sees, as {@code application/xml}
 * in UTF-8 ({@link SitemapXml}); drafts and scheduled posts never appear. Four queries whatever the
 * number of posts ({@code PostService.getSitemap}); no session is opened. Addresses are absolute,
 * built from the request ({@link SiteUrl}).
 */
public class SitemapAction
        implements Action {

    static final String CONTENT_TYPE = "application/xml; charset=UTF-8";

    private final PostService postService;

    public SitemapAction(PostService postService) {
        this.postService = postService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        String xml;
        try {
            xml = SitemapXml.of(SiteUrl.base(request), this.postService.getSitemap());
        } catch (PostServiceException e) {
            throw new ActionException("Can't read the sitemap", e);
        }
        response.setContentType(CONTENT_TYPE);
        try {
            response.getWriter().write(xml);
        } catch (IOException e) {
            throw new ActionException("Can't write the sitemap", e);
        }
        return ActionResult.written();
    }
}

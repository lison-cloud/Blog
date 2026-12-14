package by.bsuir.blog.view;

import jakarta.servlet.http.HttpServletRequest;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import by.bsuir.blog.service.PostService;
import by.bsuir.blog.service.exception.PostServiceException;

/**
 * Gives a reading page the sidebar beside its content ({@code fragment/sidebar.jspf}, which the layout
 * shows when the request has {@link #ATTRIBUTE}): the categories, the most used tags and the archive
 * months, each with its number of visible posts. The actions of the reading pages (the feed, a
 * category, a tag, a month, a post, the tag index, the about page) call it; the others have no
 * sidebar.
 * <p>
 * It is read for every such page (three statements, {@code PostService.getSidebar}), not cached: the
 * counts depend on the time (a scheduled post joins them at its date, with no write to invalidate a
 * cache) and on writes to posts, tags and categories made by three services and possibly by other
 * instances, and three grouped queries over the posts cost little next to the page's own.
 */
public final class SidebarContent {

    private static final Logger LOGGER = LogManager.getLogger(SidebarContent.class);

    /** The request attribute with the sidebar (a {@code dto.Sidebar}) */
    public static final String ATTRIBUTE = "sidebar";

    private final PostService postService;

    public SidebarContent(PostService postService) {
        this.postService = postService;
    }

    /**
     * Sets {@link #ATTRIBUTE}. If the sidebar cannot be read, the page goes on without it: it is an
     * aid to finding posts, not the page's content.
     */
    public void addTo(HttpServletRequest request) {
        try {
            request.setAttribute(ATTRIBUTE, this.postService.getSidebar());
        } catch (PostServiceException e) {
            LOGGER.warn("A page goes without its sidebar: it could not be read", e);
        }
    }
}

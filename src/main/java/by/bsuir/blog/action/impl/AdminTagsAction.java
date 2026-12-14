package by.bsuir.blog.action.impl;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.service.TagService;
import by.bsuir.blog.service.exception.TagServiceException;
import by.bsuir.blog.view.Notice;

/**
 * The admin's page of tags (request attribute {@code tags}: every tag with the number of its posts,
 * drafts included), with forms to rename, delete and merge them ({@link RenameTagAction},
 * {@link DeleteTagAction}, {@link MergeTagAction}), which come back here with a notice
 */
public class AdminTagsAction
        implements Action {

    static final ActionResult VIEW = ActionResult.forward("/WEB-INF/pages/adminTags.jsp");
    /** Where the tag actions go back to */
    static final ActionResult PAGE = ActionResult.redirect("/controller?action=adminTags");

    private final TagService tagService;

    public AdminTagsAction(TagService tagService) {
        this.tagService = tagService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        try {
            request.setAttribute("tags", this.tagService.getAllWithCounts());
        } catch (TagServiceException e) {
            throw new ActionException(e);
        }
        Notice.take(request);
        return VIEW;
    }
}

package by.bsuir.blog.action.impl;

import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.ActionResult;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.Tag;
import by.bsuir.blog.service.TagService;
import by.bsuir.blog.service.exception.TagServiceException;
import by.bsuir.blog.service.exception.ValidationException;
import by.bsuir.blog.view.Notice;

/**
 * Merges one tag into another (POST by an admin: {@code id}, the tag that goes, and {@code into}, the
 * tag that stays): the posts of the first get the second, and the first is deleted. Two equal ids are
 * a notice; an unknown tag is 404.
 */
public class MergeTagAction
        implements Action {

    /** The id of the tag that stays */
    static final String INTO_PARAM = "into";

    private final TagService tagService;

    public MergeTagAction(TagService tagService) {
        this.tagService = tagService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        long from = Action.idParameter(request, ITEM_ID);
        long into = Action.idParameter(request, INTO_PARAM);
        if (from == 0 || into == 0) {
            return Action.notFound(response);
        }
        if (from == into) {
            Notice.flash(request, Notice.failure("blog.admin.mergeself"));
            return AdminTagsAction.PAGE;
        }
        try {
            Optional<Tag> gone = this.tagService.get(from);
            Optional<Tag> kept = this.tagService.get(into);
            if (!gone.isPresent() || !kept.isPresent() || !this.tagService.merge(from, into)) {
                return Action.notFound(response);
            }
            Notice.flash(request, Notice.success("blog.admin.tagmerged", gone.get().getTitle(), kept.get().getTitle()));
        } catch (ValidationException | TagServiceException e) {
            throw new ActionException(e);
        }
        return AdminTagsAction.PAGE;
    }
}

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

/** Deletes a tag and its links to posts (POST by an admin: {@code id}); the posts stay; an unknown one is 404 */
public class DeleteTagAction
        implements Action {

    private final TagService tagService;

    public DeleteTagAction(TagService tagService) {
        this.tagService = tagService;
    }

    @Override
    public ActionResult execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {
        long id = Action.idParameter(request, ITEM_ID);
        if (id == 0) {
            return Action.notFound(response);
        }
        try {
            Optional<Tag> tag = this.tagService.get(id);
            if (!tag.isPresent()) {
                return Action.notFound(response);
            }
            this.tagService.delete(id);
            Notice.flash(request, Notice.success("blog.admin.tagdeleted", tag.get().getTitle()));
        } catch (ValidationException | TagServiceException e) {
            throw new ActionException(e);
        }
        return AdminTagsAction.PAGE;
    }
}

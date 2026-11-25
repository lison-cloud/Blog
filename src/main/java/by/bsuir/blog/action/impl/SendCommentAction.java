package by.bsuir.blog.action.impl;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import by.bsuir.blog.action.Action;
import by.bsuir.blog.action.exception.ActionException;
import by.bsuir.blog.dto.PostComment;
import by.bsuir.blog.service.PostCommentService;
import by.bsuir.blog.service.exception.ServiceException;
import by.bsuir.blog.service.exception.ValidationException;

public class SendCommentAction
        implements Action {

    private final PostCommentService postCommentService;

    public SendCommentAction(PostCommentService postCommentService) {
        this.postCommentService = postCommentService;
    }

    @Override
    public String execute(HttpServletRequest request, HttpServletResponse response) throws ActionException {

        HttpSession session = request.getSession();

        String login = (String) session.getAttribute(LOGIN_PARAM);

        String postSlug = (String) request.getParameter(SLUG_PARAM);
        String commentContent = (String) request.getParameter(COMMENT_CONTENT);

        try {
            PostComment postComment = new PostComment();
            postComment.setText(commentContent);
            postComment.setUserLogin(login);

            if (!this.postCommentService.save(postComment, postSlug)) {
                return Action.notFound(response);
            }

        } catch (ValidationException e) {
            request.setAttribute("write_failure", true);
            request.setAttribute("failure_message", "invalid data");
            return "/WEB-INF/pages/postWrite.jsp";
        } catch (ServiceException e) {
            throw new ActionException(e);
        }

        return "/blog";
    }
}

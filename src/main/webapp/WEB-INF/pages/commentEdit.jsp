<%-- Editing one's own comment (EditCommentAction; the form posts to updateComment). Request
     attributes: comment and post; comment_failure, failure_message and commentText after a refused
     text, which is shown again and announced. Cancel goes back to the comment on its post. --%>
<fmt:message key="blog.editcomment" var="editTitle" />
<c:url var="postUrl" value='${blog:postPath(post.slug)}' />
<template:base htmlTitle="${editTitle}">
    <div class="card comment-edit">
        <h1 class="page-title"><c:out value="${editTitle}" /></h1>
        <p><fmt:message key="blog.commenton" />${' '}<a href="<c:out value='${postUrl}' />"><c:out value="${post.title}" /></a></p>
        <c:if test="${comment_failure}">
            <p id="comment-error" class="form-failure-content" role="alert"><fmt:message key="${failure_message}" /></p>
        </c:if>
        <form class="stacked-form" action="<c:url value='/controller'><c:param name='action' value='updateComment' /></c:url>" method="post">
            <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
            <input type="hidden" name="commentId" value="<c:out value='${comment.id}' />">
            <div class="form-field">
                <label for="comment-content"><fmt:message key="blog.yourcomment" /> <span class="required-mark" aria-hidden="true">(<fmt:message key="blog.required" />)</span></label>
                <textarea id="comment-content" name="comment-content" rows="8" required
                          aria-describedby="${comment_failure ? 'comment-error ' : ''}comment-licence" ${comment_failure ? 'aria-invalid="true"' : ''}><c:out value="${comment_failure ? commentText : comment.text}" /></textarea>
                <%-- the comment stays under CC BY 4.0, like the posts --%>
                <fmt:message key="blog.licence.url" var="licenceUrl" />
                <p id="comment-licence" class="form-hint licence-note"><fmt:message key="blog.licence.comment" />${' '}<a href="<c:out value='${licenceUrl}' />" rel="license"><fmt:message key="blog.licence.name" /></a>.</p>
            </div>
            <div class="form-actions">
                <button type="submit" class="button button-primary"><fmt:message key="blog.save" /></button>
                <a href="<c:out value='${postUrl}' />#comment-<c:out value='${comment.id}' />" class="post-manage-link"><fmt:message key="blog.cancel" /></a>
            </div>
        </form>
    </div>
</template:base>

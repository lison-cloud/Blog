<%-- The admin's moderation queue (AdminCommentsAction, decision 11): the comments that wait for
     approval, oldest first. Request attributes: comments (dto.PostComment of this page, with their
     post's title and slug), listPage (the dto.Page, for the pagination links) and notice (after an
     approval or a deletion). Each comment has its post as a heading, its author, date and text (plain
     text, escaped by blog:paragraphs), and Approve and Delete: POST forms with the CSRF token that
     carry the page to come back to, whose accessible names say whose comment of when (review B13). --%>
<fmt:message key="blog.admin.comments" var="adminTitle" />
<template:base htmlTitle="${adminTitle}">
    <div class="admin">
        <%@ include file="/WEB-INF/fragment/adminNav.jspf" %>
        <h1 class="page-title"><c:out value="${adminTitle}" /></h1>
        <%@ include file="/WEB-INF/fragment/notice.jspf" %>
        <p class="admin-intro"><fmt:message key="blog.moderation.intro" /></p>
        <c:choose>
            <c:when test="${empty comments}">
                <p class="empty-state card"><fmt:message key="blog.moderation.empty" /></p>
            </c:when>
            <c:otherwise>
                <c:forEach items="${comments}" var="comment">
                    <fmt:formatDate value="${comment.publishedAt}" type="both" dateStyle="long" timeStyle="short" timeZone="UTC" var="commentDate" />
                    <fmt:message key="blog.a11y.approvecomment" var="approveLabel"><fmt:param value="${comment.userLogin}" /><fmt:param value="${commentDate}" /></fmt:message>
                    <fmt:message key="blog.a11y.deletecomment" var="deleteLabel"><fmt:param value="${comment.userLogin}" /><fmt:param value="${commentDate}" /></fmt:message>
                    <article class="card queue-item" id="comment-<c:out value='${comment.id}' />">
                        <h2 class="queue-post"><fmt:message key="blog.commenton" />${' '}<a href="<c:url value='${blog:postPath(comment.postSlug)}' />"><c:out value="${comment.postTitle}" /></a></h2>
                        <div class="meta-info">
                            <a href="<c:url value='${blog:authorPath(comment.userLogin)}' />" class="user-login-link"><c:out value="${comment.userLogin}" /></a>
                            <span class="meta-info-time"><format:date value="${comment.publishedAt}" /></span>
                            <c:if test="${not empty comment.updatedAt}">
                                <span class="comment-edited"><fmt:message key="blog.edited" />${' '}<format:date value="${comment.updatedAt}" /></span>
                            </c:if>
                        </div>
                        <div class="comment-text">
                            ${blog:paragraphs(comment.text)}
                        </div>
                        <div class="queue-actions">
                            <form class="inline-form" action="<c:url value='/controller'><c:param name='action' value='approveComment' /></c:url>" method="post">
                                <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
                                <input type="hidden" name="commentId" value="<c:out value='${comment.id}' />">
                                <input type="hidden" name="page" value="<c:out value='${listPage.number}' />">
                                <button type="submit" class="button button-small" aria-label="<c:out value='${approveLabel}' />"><fmt:message key="blog.moderation.approve" /></button>
                            </form>
                            <form class="inline-form" action="<c:url value='/controller'><c:param name='action' value='deleteWaitingComment' /></c:url>" method="post">
                                <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
                                <input type="hidden" name="commentId" value="<c:out value='${comment.id}' />">
                                <input type="hidden" name="page" value="<c:out value='${listPage.number}' />">
                                <button type="submit" class="button button-small" aria-label="<c:out value='${deleteLabel}' />"><fmt:message key="blog.delete" /></button>
                            </form>
                        </div>
                    </article>
                </c:forEach>
            </c:otherwise>
        </c:choose>
        <%@ include file="/WEB-INF/fragment/pagination.jspf" %>
    </div>
</template:base>

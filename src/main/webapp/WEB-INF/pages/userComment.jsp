<%-- The "Comments" tab of a user page. Request attributes: user, and posts: the posts the user
     commented on (drafts only for a viewer who may open them), each once, with only that user's
     comments in post.comments (those waiting for approval only for the user and admins, marked). --%>
<fmt:message key="blog.comments" var="tabName" />
<fmt:message key="blog.usertab" var="userTitle"><fmt:param value="${user.login}" /><fmt:param value="${tabName}" /></fmt:message>
<template:base htmlTitle="${userTitle}">
    <%@ include file="/WEB-INF/fragment/userDetail.jspf" %>
        <div class="user-comments">
            <c:if test="${empty posts}">
                <p class="empty-state"><fmt:message key="blog.nousercomments" /></p>
            </c:if>
            <c:forEach items="${posts}" var="post">
                <c:url var="postUrl" value='${blog:postPath(post.slug)}' />
                <article class="comment-post card">
                    <div class="post-content-title">
                        <h2 class="post-title">
                            <a href="<c:out value='${postUrl}' />" class="post-title-link"><c:out value="${post.title}" /></a>
                            <c:if test="${not post.published}">
                                <span class="post-draft"><fmt:message key="blog.draft" /></span>
                            </c:if>
                        </h2>
                        <div class="meta-info">
                            <fmt:message key="blog.postby" />${' '}
                            <a href="<c:url value='${blog:authorPath(post.userLogin)}' />" class="user-login-link"><c:out value="${post.userLogin}" /></a>
                        </div>
                    </div>
                    <c:forEach items="${post.comments}" var="comment">
                        <div class="comment">
                            <div class="meta-info">
                                <span class="meta-info-time">
                                    <a href="<c:out value='${postUrl}' />#comment-<c:out value='${comment.id}' />"><format:date value="${comment.publishedAt}" /></a>
                                </span>
                                <%-- listed only for its author and admins until an admin approves it --%>
                                <c:if test="${not comment.approved}">
                                    <span class="post-draft comment-waiting"><fmt:message key="blog.comment.waiting" /></span>
                                </c:if>
                                <c:if test="${not empty comment.updatedAt}">
                                    <span class="comment-edited"><fmt:message key="blog.edited" />${' '}<format:date value="${comment.updatedAt}" /></span>
                                </c:if>
                            </div>
                            <div class="comment-text">
                                ${blog:paragraphs(comment.text)}
                            </div>
                        </div>
                    </c:forEach>
                </article>
            </c:forEach>
        </div>
</template:base>

<%-- Asks before a post is deleted. Request attribute: post. The form posts to deletePost. --%>
<fmt:message key="blog.deletepost" var="deleteTitle" />
<template:base htmlTitle="${deleteTitle}">
    <div class="card">
        <h1 class="page-title"><c:out value="${deleteTitle}" /></h1>
        <p><fmt:message key="blog.deletepostquestion" /></p>
        <p><b><c:out value="${post.title}" /></b>
            (<c:out value="${post.userLogin}" />, <fmt:message key="blog.comments" />: <c:out value="${fn:length(post.comments)}" />)</p>
        <div class="form-actions">
            <form class="inline-form" action="<c:url value='/controller'><c:param name='action' value='deletePost' /></c:url>" method="post">
                <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
                <input type="hidden" name="postId" value="<c:out value='${post.id}' />">
                <button type="submit" class="button button-danger"><fmt:message key="blog.delete" /></button>
            </form>
            <a href="<c:url value='${blog:postPath(post.slug)}' />" class="post-manage-link"><fmt:message key="blog.cancel" /></a>
        </div>
    </div>
</template:base>

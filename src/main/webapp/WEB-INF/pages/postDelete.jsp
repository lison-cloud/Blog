<%-- Asks before a post is deleted. Request attribute: post. The form posts to deletePost. --%>
<fmt:message key="blog.deletepost" var="deleteTitle" />
<template:base htmlTitle="${deleteTitle}">
    <div class="post">
        <div class="post-content">
            <div class="post-content-title">
                <h2 class="post-title"><c:out value="${deleteTitle}" /></h2>
            </div>
            <div class="post-content-body">
                <p><fmt:message key="blog.deletepostquestion" /></p>
                <p><b><c:out value="${post.title}" /></b>
                    (<c:out value="${post.userLogin}" />, <fmt:message key="blog.comments" />: <c:out value="${fn:length(post.comments)}" />)</p>
                <form class="inline-form" action="<c:url value=''>
                    <c:param name='action' value='deletePost' />
                    </c:url>" method="post">
                    <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
                    <input type="hidden" name="postId" value="<c:out value='${post.id}' />">
                    <input type="submit" value="<fmt:message key='blog.delete' />" style="padding: 10px 5px;">
                </form>
                <a href="<c:url value=''>
                    <c:param name='action' value='postDetail' />
                    <c:param name='postSlug' value='${post.slug}' />
                    </c:url>" class="post-manage-link"><fmt:message key="blog.cancel" /></a>
            </div>
        </div>
    </div>
</template:base>

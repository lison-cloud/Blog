<%-- The "Posts" tab of a user page (UserPostAction). Request attributes: user, posts, postPage
     and languageFilter. --%>
<fmt:message key="blog.posts" var="tabName" />
<fmt:message key="blog.usertab" var="userTitle"><fmt:param value="${user.login}" /><fmt:param value="${tabName}" /></fmt:message>
<template:base htmlTitle="${userTitle}">
    <%@ include file="/WEB-INF/fragment/userDetail.jspf" %>
    <%@ include file="/WEB-INF/fragment/languageFilter.jspf" %>
    <div class="content-post-list">
        <%@ include file="/WEB-INF/fragment/post.jspf" %>
        <%@ include file="/WEB-INF/fragment/pagination.jspf" %>
    </div>
</template:base>

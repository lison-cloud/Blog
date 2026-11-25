<%-- A list of posts (DefaultAction: the feed; RelatedPostAction: a category or a tag). Request
     attributes: posts and postPage (PostList), and listCategory or listTag for a category or tag list.
     The heading names the list; the window's title is the blog's name on the feed. --%>
<c:choose>
    <c:when test="${not empty listCategory}">
        <fmt:message key="blog.category.${listCategory.slug}" var="translated" />
        <c:set var="listTitle" value="${fn:startsWith(translated, '???') ? listCategory.title : translated}" />
        <c:set var="windowTitle" value="${listTitle}" />
    </c:when>
    <c:when test="${not empty listTag}">
        <fmt:message key="blog.tagheading" var="listTitle"><fmt:param value="${listTag}" /></fmt:message>
        <c:set var="windowTitle" value="${listTitle}" />
    </c:when>
    <c:otherwise>
        <fmt:message key="blog.latestposts" var="listTitle" />
        <fmt:message key="blog.name" var="windowTitle" />
    </c:otherwise>
</c:choose>
<template:base htmlTitle="${windowTitle}">
    <h1 class="page-title"><c:out value="${listTitle}" /></h1>
    <div class="content-post-list">
        <%@ include file="/WEB-INF/fragment/post.jspf" %>
        <%@ include file="/WEB-INF/fragment/pagination.jspf" %>
    </div>
</template:base>

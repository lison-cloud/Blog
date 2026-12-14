<%-- A list of posts (DefaultAction: the feed; RelatedPostAction: a category or a tag; ArchiveAction: a
     month). Request attributes: posts, postPage and languageFilter (PostList), and listCategory, listTag or
     archiveYear and archiveMonth for a category, tag or month.
     The heading names the list; the window's title is the blog's name on the feed. --%>
<c:choose>
    <c:when test="${not empty listCategory}">
        <c:set var="listTitle" value="${listCategory.titleIn(pageLang)}" />
        <c:set var="windowTitle" value="${listTitle}" />
    </c:when>
    <c:when test="${not empty archiveMonth}">
        <fmt:message key="blog.archiveheading" var="listTitle"><fmt:param value="${blog:monthName(archiveYear, archiveMonth, pageLang)}" /></fmt:message>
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
    <%@ include file="/WEB-INF/fragment/languageFilter.jspf" %>
    <div class="content-post-list">
        <%@ include file="/WEB-INF/fragment/post.jspf" %>
        <%@ include file="/WEB-INF/fragment/pagination.jspf" %>
    </div>
</template:base>

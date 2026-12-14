<%-- Search results (SearchAction). Request attributes: searchText (the trimmed text, absent when
     nothing was asked), posts, postPage and languageFilter. The text is printed only through c:out. --%>
<fmt:message key="blog.search" var="searchTitle" />
<template:base htmlTitle="${searchTitle}">
    <div class="content-post-list">
        <c:choose>
            <c:when test="${empty searchText}">
                <h1 class="page-title"><c:out value="${searchTitle}" /></h1>
                <p class="search-hint"><fmt:message key="blog.searchhint" /></p>
            </c:when>
            <c:otherwise>
                <h1 class="page-title"><fmt:message key="blog.searchresults"><fmt:param><c:out value="${searchText}" /></fmt:param><fmt:param value="${postPage.total}" /></fmt:message></h1>
                <%@ include file="/WEB-INF/fragment/languageFilter.jspf" %>
                <%@ include file="/WEB-INF/fragment/post.jspf" %>
                <%@ include file="/WEB-INF/fragment/pagination.jspf" %>
            </c:otherwise>
        </c:choose>
    </div>
</template:base>

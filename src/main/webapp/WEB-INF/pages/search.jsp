<%-- Search results (SearchAction). Request attributes: searchText (the trimmed text, absent when
     nothing was asked), posts and postPage. The text is printed only through c:out. --%>
<fmt:message key="blog.search" var="searchTitle" />
<template:base htmlTitle="${searchTitle}">
    <div class="content-post-list">
        <c:choose>
            <c:when test="${empty searchText}">
                <p class="search-hint"><fmt:message key="blog.searchhint" /></p>
            </c:when>
            <c:otherwise>
                <h2 class="search-title"><fmt:message key="blog.searchresults"><fmt:param><c:out value="${searchText}" /></fmt:param><fmt:param value="${postPage.total}" /></fmt:message></h2>
                <%@ include file="/WEB-INF/fragment/post.jspf" %>
                <%@ include file="/WEB-INF/fragment/pagination.jspf" %>
            </c:otherwise>
        </c:choose>
    </div>
</template:base>

<%-- The logged-in member's saved posts (SavedPostsAction, S14): a private list, the newest saved
     first, of the posts they may still see. Request attributes: posts, postPage and languageFilter
     (PostList). The cards are those of the other lists; each post's page has the button that
     unsaves it. --%>
<fmt:message key="blog.saved.title" var="savedTitle" />
<template:base htmlTitle="${savedTitle}">
    <h1 class="page-title"><c:out value="${savedTitle}" /></h1>
    <p class="page-intro"><fmt:message key="blog.saved.intro" /></p>
    <%@ include file="/WEB-INF/fragment/languageFilter.jspf" %>
    <div class="content-post-list">
        <%@ include file="/WEB-INF/fragment/post.jspf" %>
        <%@ include file="/WEB-INF/fragment/pagination.jspf" %>
    </div>
</template:base>

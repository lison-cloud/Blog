<fmt:message key="blog.name" var="blogName" />
<template:base htmlTitle="${blogName}">
    <div class="content-post-list">
        <%@ include file="/WEB-INF/fragment/post.jspf" %>
                    <%@ include file="/WEB-INF/fragment/pagination.jspf" %>
    </div>
</template:base>
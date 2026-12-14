<fmt:message key="blog.forbidden" var="forbiddenTitle" />
<template:base htmlTitle="${forbiddenTitle}">
    <div class="card">
        <h1 class="page-title"><c:out value="${forbiddenTitle}" /></h1>
        <p><fmt:message key="blog.forbiddentext" /></p>
        <p><a href="<c:url value='${blog:homePath()}' />"><fmt:message key="blog.tohome" /></a></p>
    </div>
</template:base>

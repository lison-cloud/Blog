<fmt:message key="blog.methodnotallowed" var="methodTitle" />
<template:base htmlTitle="${methodTitle}">
    <div class="card">
        <h1 class="page-title"><c:out value="${methodTitle}" /></h1>
        <p><fmt:message key="blog.methodnotallowedtext" /></p>
        <p><a href="<c:url value='${blog:homePath()}' />"><fmt:message key="blog.tohome" /></a></p>
    </div>
</template:base>

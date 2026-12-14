<fmt:message key="blog.notfound" var="notFoundTitle" />
<template:base htmlTitle="${notFoundTitle}">
    <div class="card">
        <h1 class="page-title"><c:out value="${notFoundTitle}" /></h1>
        <p><fmt:message key="blog.notfoundtext" /></p>
        <p><a href="<c:url value='${blog:homePath()}' />"><fmt:message key="blog.tohome" /></a></p>
    </div>
</template:base>

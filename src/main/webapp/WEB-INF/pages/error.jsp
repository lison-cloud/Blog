<fmt:message key="blog.servererror" var="serverErrorTitle" />
<template:base htmlTitle="${serverErrorTitle}">
    <div class="card">
        <h1 class="page-title"><c:out value="${serverErrorTitle}" /></h1>
        <p><fmt:message key="blog.servererrortext" /></p>
        <p><a href="<c:url value='${blog:homePath()}' />"><fmt:message key="blog.tohome" /></a></p>
    </div>
</template:base>

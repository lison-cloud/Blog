<fmt:message key="blog.notfound" var="notFoundTitle" />
<template:base htmlTitle="${notFoundTitle}">
    <div class="post">
        <div class="post-content">
            <div class="post-content-title">
                <h2 class="post-title"><c:out value="${notFoundTitle}" /></h2>
            </div>
            <div class="post-content-body">
                <p><fmt:message key="blog.notfoundtext" /></p>
                <p><a href="<c:url value='/' />"><fmt:message key="blog.tohome" /></a></p>
            </div>
        </div>
    </div>
</template:base>

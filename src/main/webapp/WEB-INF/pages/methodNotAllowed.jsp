<fmt:message key="blog.methodnotallowed" var="methodTitle" />
<template:base htmlTitle="${methodTitle}">
    <div class="post">
        <div class="post-content">
            <div class="post-content-title">
                <h2 class="post-title"><c:out value="${methodTitle}" /></h2>
            </div>
            <div class="post-content-body">
                <p><fmt:message key="blog.methodnotallowedtext" /></p>
                <p><a href="<c:url value='/' />"><fmt:message key="blog.tohome" /></a></p>
            </div>
        </div>
    </div>
</template:base>

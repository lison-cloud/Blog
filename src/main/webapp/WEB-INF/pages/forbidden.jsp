<fmt:message key="blog.forbidden" var="forbiddenTitle" />
<template:base htmlTitle="${forbiddenTitle}">
    <div class="post">
        <div class="post-content">
            <div class="post-content-title">
                <h2 class="post-title"><c:out value="${forbiddenTitle}" /></h2>
            </div>
            <div class="post-content-body">
                <p><fmt:message key="blog.forbiddentext" /></p>
                <p><a href="<c:url value='/' />"><fmt:message key="blog.tohome" /></a></p>
            </div>
        </div>
    </div>
</template:base>

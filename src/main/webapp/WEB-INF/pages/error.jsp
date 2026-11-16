<fmt:message key="blog.servererror" var="serverErrorTitle" />
<template:base htmlTitle="${serverErrorTitle}">
    <div class="post">
        <div class="post-content">
            <div class="post-content-title">
                <h2 class="post-title"><c:out value="${serverErrorTitle}" /></h2>
            </div>
            <div class="post-content-body">
                <p><fmt:message key="blog.servererrortext" /></p>
                <p><a href="<c:url value='/' />"><fmt:message key="blog.tohome" /></a></p>
            </div>
        </div>
    </div>
</template:base>

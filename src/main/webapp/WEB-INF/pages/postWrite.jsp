<%-- The post editor, for a new post or, when post has an id, for editing that post. Request
     attributes: categories (from the database); post and postTags when editing or when a sent post
     comes back with an error; write_failure and failure_message for that error. --%>
<c:set var="editing" value="${not empty post and post.id > 0}" />
<c:choose>
    <c:when test="${editing}"><fmt:message key="blog.editpost" var="editorTitle" /></c:when>
    <c:otherwise><fmt:message key="blog.wpost" var="editorTitle" /></c:otherwise>
</c:choose>
<template:base htmlTitle="${editorTitle}">
    <div class="post-write-area">
        <div class="post-content-meta" style="padding: 0 0 10px;">
            <div class="meta-info">
                <span class="meta-info-user">
                    <a href="<c:url value=''>
                        <c:param name='action' value='userProfile' />
                        <c:param name='userLogin' value='${account.login}' />
                        </c:url>" class="user-login-link">
                        <c:out value="${account.login}" />
                    </a>
                </span>
            </div>
        </div>
        <h2 class="post-title"><c:out value="${editorTitle}" /></h2>
        <c:if test="${write_failure}">
            <div class="form-failure-content">
                <fmt:message key="${failure_message}" />
            </div>
        </c:if>
        <form class="post-write" action="<c:url value=''>
            <c:param name='action' value="${editing ? 'updatePost' : 'sendPost'}" />
            </c:url>" method="post">
            <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
            <c:if test="${editing}">
                <input type="hidden" name="postId" value="<c:out value='${post.id}' />">
            </c:if>
            <div style="padding: 0 0 10px;">
                <label for="type">
                    <fmt:message key="blog.type" />:
                </label>
                <select id="type" name="type">
                    <option value="draft">
                        <fmt:message key="blog.draft" />
                    </option>
                    <option value="publish" ${post.published ? 'selected' : ''}>
                        <fmt:message key="blog.publish" />
                    </option>
                </select>
            </div>
            <%-- the publication date, in UTC like every date of the blog; empty means "now" when
                 publishing (a published post keeps its date), and a later date schedules the post.
                 After a failed send the typed value comes back as it was. --%>
            <c:choose>
                <c:when test="${not empty param.publishedAt}"><c:set var="publishedAtValue" value="${param.publishedAt}" /></c:when>
                <c:when test="${not empty post.publishedAt}"><fmt:formatDate var="publishedAtValue" value="${post.publishedAt}" pattern="yyyy-MM-dd'T'HH:mm" timeZone="UTC" /></c:when>
            </c:choose>
            <div class="post-schedule" style="padding: 0 0 10px;">
                <label for="publishedAt">
                    <fmt:message key="blog.publishat" />:
                </label>
                <input type="datetime-local" id="publishedAt" name="publishedAt" value="<c:out value='${publishedAtValue}' />" aria-describedby="publishedAt-hint">
                <span id="publishedAt-hint" class="form-hint"><fmt:message key="blog.publishathint" /></span>
            </div>
            <div style="padding: 0 0 10px;">
                <label for="category">
                    <fmt:message key="blog.category" />:
                </label>
                <select id="category" name="category">
                    <c:forEach items="${categories}" var="category">
                        <option value="<c:out value='${category.slug}' />" ${category.id == post.category.id ? 'selected' : ''}>
                            <format:category category="${category}" />
                        </option>
                    </c:forEach>
                </select>
            </div>
            <div class="post-title" style="width: 100%;">
                <input type="text" name="title" maxlength="75" value="<c:out value='${post.title}' />"
                       placeholder="<fmt:message key='blog.title' />" required>
            </div>
            <div class="post-body" style="width: 100%;">
                <textarea name="content" placeholder="<fmt:message key='blog.text' />" aria-describedby="content-hint"><c:out value="${post.content}" /></textarea>
                <span id="content-hint" class="form-hint"><fmt:message key="blog.markdownhint" /></span>
            </div>
            <div class="post-tags" style="width: 100%;">
                <input type="text" name="tag" value="<c:out value='${postTags}' />" placeholder="<fmt:message key='blog.tag' />">
            </div>
            <div class="post-bottom" style="padding: 10px 0;">
                <input type="submit" value="<fmt:message key='blog.save' />" style="padding: 10px 5px;">
            </div>
        </form>
    </div>
</template:base>

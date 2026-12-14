<%-- The post editor, for a new post or, when post has an id, for editing that post. Request
     attributes: categories (from the database); post and postTags when editing or when a sent post
     comes back with an error (a new post's language is the interface language until chosen); write_failure and failure_message for that error, announced and tied
     to the field it is about (the date for blog.baddate, else the title). --%>
<c:set var="editing" value="${not empty post and post.id > 0}" />
<c:choose>
    <c:when test="${editing}"><fmt:message key="blog.editpost" var="editorTitle" /></c:when>
    <c:otherwise><fmt:message key="blog.wpost" var="editorTitle" /></c:otherwise>
</c:choose>
<c:set var="dateError" value="${write_failure and failure_message == 'blog.baddate'}" />
<c:set var="titleError" value="${write_failure and failure_message != 'blog.baddate'}" />
<template:base htmlTitle="${editorTitle}">
    <div class="card post-write-area">
        <h1 class="page-title"><c:out value="${editorTitle}" /></h1>
        <p class="meta-info">
            <a href="<c:url value='${blog:authorPath(account.login)}' />" class="user-login-link"><c:out value="${account.login}" /></a>
        </p>
        <c:if test="${write_failure}">
            <p id="editor-error" class="form-failure-content" role="alert"><fmt:message key="${failure_message}" /></p>
        </c:if>
        <form class="stacked-form post-write" action="<c:url value='/controller'><c:param name='action' value="${editing ? 'updatePost' : 'sendPost'}" /></c:url>" method="post">
            <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
            <c:if test="${editing}">
                <input type="hidden" name="postId" value="<c:out value='${post.id}' />">
            </c:if>
            <div class="form-row">
                <div class="form-field">
                    <label for="type"><fmt:message key="blog.type" /></label>
                    <select id="type" name="type" aria-describedby="licence-note">
                        <option value="draft"><fmt:message key="blog.draft" /></option>
                        <option value="publish" ${post.published ? 'selected' : ''}><fmt:message key="blog.publish" /></option>
                    </select>
                </div>
                <%-- the language the post is written in (S9): its page and cards mark it with lang="..." --%>
                <c:set var="postLanguage" value="${empty post ? pageLang : post.language}" />
                <div class="form-field">
                    <label for="postLanguage"><fmt:message key="blog.postlanguage" /></label>
                    <select id="postLanguage" name="postLanguage">
                        <option value="en" lang="en" ${postLanguage == 'en' ? 'selected' : ''}><fmt:message key="blog.postlang.en" /></option>
                        <option value="ru" lang="ru" ${postLanguage == 'ru' ? 'selected' : ''}><fmt:message key="blog.postlang.ru" /></option>
                    </select>
                </div>
                <div class="form-field">
                    <label for="category"><fmt:message key="blog.category" /></label>
                    <select id="category" name="category">
                        <c:forEach items="${categories}" var="category">
                            <option value="<c:out value='${category.slug}' />" ${category.id == post.category.id ? 'selected' : ''}><format:category category="${category}" /></option>
                        </c:forEach>
                    </select>
                </div>
            </div>
            <%-- the publication date, in UTC like every date of the blog; empty means "now" when
                 publishing (a published post keeps its date), and a later date schedules the post.
                 After a failed send the typed value comes back as it was. --%>
            <c:choose>
                <c:when test="${not empty param.publishedAt}"><c:set var="publishedAtValue" value="${param.publishedAt}" /></c:when>
                <c:when test="${not empty post.publishedAt}"><fmt:formatDate var="publishedAtValue" value="${post.publishedAt}" pattern="yyyy-MM-dd'T'HH:mm" timeZone="UTC" /></c:when>
            </c:choose>
            <div class="form-field">
                <label for="publishedAt"><fmt:message key="blog.publishat" /></label>
                <input type="datetime-local" id="publishedAt" name="publishedAt" value="<c:out value='${publishedAtValue}' />"
                       aria-describedby="publishedAt-hint${dateError ? ' editor-error' : ''}" ${dateError ? 'aria-invalid="true"' : ''}>
                <span id="publishedAt-hint" class="form-hint"><fmt:message key="blog.publishathint" /></span>
            </div>
            <div class="form-field">
                <label for="title"><fmt:message key="blog.title" /> <span class="required-mark" aria-hidden="true">(<fmt:message key="blog.required" />)</span></label>
                <input type="text" id="title" name="title" maxlength="75" value="<c:out value='${post.title}' />" required
                       ${titleError ? 'aria-invalid="true" aria-describedby="editor-error"' : ''}>
            </div>
            <div class="form-field">
                <label for="content"><fmt:message key="blog.text" /></label>
                <textarea id="content" name="content" rows="18" aria-describedby="content-hint"><c:out value="${post.content}" /></textarea>
                <span id="content-hint" class="form-hint"><fmt:message key="blog.markdownhint" /></span>
            </div>
            <div class="form-field">
                <label for="tags"><fmt:message key="blog.tag" /></label>
                <input type="text" id="tags" name="tag" value="<c:out value='${postTags}' />">
            </div>
            <%-- what publishing means for the post's licence, next to the button that publishes; the
                 type select names it too, so a screen reader hears it on the way to the button --%>
            <fmt:message key="blog.licence.url" var="licenceUrl" />
            <p id="licence-note" class="form-hint licence-note"><fmt:message key="blog.licence.publish" />${' '}<a href="<c:out value='${licenceUrl}' />" rel="license"><fmt:message key="blog.licence.name" /></a>.</p>
            <div class="form-actions">
                <button type="submit" class="button button-primary" aria-describedby="licence-note"><fmt:message key="blog.save" /></button>
            </div>
        </form>
    </div>
</template:base>

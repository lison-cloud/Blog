<%-- The admin's tags (AdminTagsAction). Request attributes: tags (dto.TagCount: every tag with the
     number of its posts, drafts included, by title) and notice (after an admin action). Every change
     is a POST form with the CSRF token. --%>
<fmt:message key="blog.admin.tags" var="adminTitle" />
<template:base htmlTitle="${adminTitle}">
    <div class="admin">
        <%@ include file="/WEB-INF/fragment/adminNav.jspf" %>
        <h1 class="page-title"><c:out value="${adminTitle}" /></h1>
        <%@ include file="/WEB-INF/fragment/notice.jspf" %>
        <div class="table-scroll" role="region" aria-label="<c:out value='${adminTitle}' />" tabindex="0">
        <table class="admin-table">
            <thead>
                <tr>
                    <th><fmt:message key="blog.title" /></th>
                    <th><fmt:message key="blog.posts" /></th>
                    <th><span class="visually-hidden"><fmt:message key="blog.admin.actions" /></span></th>
                </tr>
            </thead>
            <tbody>
                <c:forEach items="${tags}" var="tag">
                    <%-- each row's controls name their tag (review B13) --%>
                    <fmt:message key="blog.a11y.tagtitle" var="titleLabel"><fmt:param value="${tag.title}" /></fmt:message>
                    <fmt:message key="blog.a11y.renametag" var="renameLabel"><fmt:param value="${tag.title}" /></fmt:message>
                    <fmt:message key="blog.a11y.deletetag" var="deleteLabel"><fmt:param value="${tag.title}" /></fmt:message>
                    <tr>
                        <td>
                            <form action="<c:url value='/controller'><c:param name='action' value='renameTag' /></c:url>" method="post">
                                <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
                                <input type="hidden" name="id" value="<c:out value='${tag.id}' />">
                                <input type="text" name="title" maxlength="100" required value="<c:out value='${tag.title}' />" aria-label="<c:out value='${titleLabel}' />">
                                <button type="submit" class="button button-small" aria-label="<c:out value='${renameLabel}' />"><fmt:message key='blog.admin.rename' /></button>
                            </form>
                        </td>
                        <td><c:out value="${tag.posts}" /></td>
                        <td>
                            <form action="<c:url value='/controller'><c:param name='action' value='deleteTag' /></c:url>" method="post">
                                <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
                                <input type="hidden" name="id" value="<c:out value='${tag.id}' />">
                                <button type="submit" class="button button-small" aria-label="<c:out value='${deleteLabel}' />"><fmt:message key='blog.delete' /></button>
                            </form>
                        </td>
                    </tr>
                </c:forEach>
            </tbody>
        </table>
        </div>
        <h2 class="section-title"><fmt:message key="blog.admin.mergetags" /></h2>
        <form class="inline-fields" action="<c:url value='/controller'><c:param name='action' value='mergeTag' /></c:url>" method="post">
            <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
            <label for="mergeFrom"><fmt:message key="blog.admin.mergefrom" /></label>
            <select id="mergeFrom" name="id">
                <c:forEach items="${tags}" var="tag"><option value="<c:out value='${tag.id}' />"><c:out value="${tag.title}" /></option></c:forEach>
            </select>
            <label for="mergeInto"><fmt:message key="blog.admin.mergeinto" /></label>
            <select id="mergeInto" name="into">
                <c:forEach items="${tags}" var="tag"><option value="<c:out value='${tag.id}' />"><c:out value="${tag.title}" /></option></c:forEach>
            </select>
            <button type="submit" class="button button-small"><fmt:message key='blog.admin.merge' /></button>
        </form>
    </div>
</template:base>

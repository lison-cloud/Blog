<%-- The admin's tags (AdminTagsAction). Request attributes: tags (dto.TagCount: every tag with the
     number of its posts, drafts included, by title) and notice (after an admin action). Every change
     is a POST form with the CSRF token. --%>
<fmt:message key="blog.admin.tags" var="adminTitle" />
<template:base htmlTitle="${adminTitle}">
    <div class="admin">
        <%@ include file="/WEB-INF/fragment/adminNav.jspf" %>
        <h2 class="post-title"><c:out value="${adminTitle}" /></h2>
        <%@ include file="/WEB-INF/fragment/notice.jspf" %>
        <table class="admin-table">
            <thead>
                <tr>
                    <th><fmt:message key="blog.title" /></th>
                    <th><fmt:message key="blog.posts" /></th>
                    <th></th>
                </tr>
            </thead>
            <tbody>
                <c:forEach items="${tags}" var="tag">
                    <tr>
                        <td>
                            <form action="<c:url value=''><c:param name='action' value='renameTag' /></c:url>" method="post">
                                <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
                                <input type="hidden" name="id" value="<c:out value='${tag.id}' />">
                                <input type="text" name="title" maxlength="100" required value="<c:out value='${tag.title}' />" aria-label="<fmt:message key='blog.title' />">
                                <input type="submit" value="<fmt:message key='blog.admin.rename' />">
                            </form>
                        </td>
                        <td><c:out value="${tag.posts}" /></td>
                        <td>
                            <form action="<c:url value=''><c:param name='action' value='deleteTag' /></c:url>" method="post">
                                <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
                                <input type="hidden" name="id" value="<c:out value='${tag.id}' />">
                                <input type="submit" value="<fmt:message key='blog.delete' />">
                            </form>
                        </td>
                    </tr>
                </c:forEach>
            </tbody>
        </table>
        <h3><fmt:message key="blog.admin.mergetags" /></h3>
        <form action="<c:url value=''><c:param name='action' value='mergeTag' /></c:url>" method="post">
            <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
            <label for="mergeFrom"><fmt:message key="blog.admin.mergefrom" /></label>
            <select id="mergeFrom" name="id">
                <c:forEach items="${tags}" var="tag"><option value="<c:out value='${tag.id}' />"><c:out value="${tag.title}" /></option></c:forEach>
            </select>
            <label for="mergeInto"><fmt:message key="blog.admin.mergeinto" /></label>
            <select id="mergeInto" name="into">
                <c:forEach items="${tags}" var="tag"><option value="<c:out value='${tag.id}' />"><c:out value="${tag.title}" /></option></c:forEach>
            </select>
            <input type="submit" value="<fmt:message key='blog.admin.merge' />">
        </form>
    </div>
</template:base>

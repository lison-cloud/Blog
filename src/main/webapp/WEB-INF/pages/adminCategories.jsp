<%-- The admin's categories (AdminCategoriesAction). Request attributes: categories (every category,
     in id order) and notice (after an admin action). Every change is a POST form with the CSRF token. --%>
<fmt:message key="blog.admin.categories" var="adminTitle" />
<template:base htmlTitle="${adminTitle}">
    <div class="admin">
        <%@ include file="/WEB-INF/fragment/adminNav.jspf" %>
        <h1 class="page-title"><c:out value="${adminTitle}" /></h1>
        <%@ include file="/WEB-INF/fragment/notice.jspf" %>
        <p class="form-hint"><fmt:message key="blog.admin.categoryhint" /></p>
        <div class="table-scroll" role="region" aria-label="<c:out value='${adminTitle}' />" tabindex="0">
        <table class="admin-table">
            <thead>
                <tr>
                    <th><fmt:message key="blog.admin.shownas" /></th>
                    <th><fmt:message key="blog.title" /></th>
                    <th><fmt:message key="blog.admin.slug" /></th>
                    <th><span class="visually-hidden"><fmt:message key="blog.admin.actions" /></span></th>
                </tr>
            </thead>
            <tbody>
                <c:forEach items="${categories}" var="category">
                    <tr>
                        <td><a href="<c:url value=''>
                                <c:param name='action' value='relatedPost' />
                                <c:param name='category' value='${category.slug}' />
                                </c:url>"><format:category category="${category}" /></a></td>
                        <td>
                            <form action="<c:url value=''><c:param name='action' value='renameCategory' /></c:url>" method="post">
                                <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
                                <input type="hidden" name="id" value="<c:out value='${category.id}' />">
                                <input type="text" name="title" maxlength="75" required value="<c:out value='${category.title}' />" aria-label="<fmt:message key='blog.title' />">
                                <button type="submit" class="button button-small"><fmt:message key='blog.admin.rename' /></button>
                            </form>
                        </td>
                        <td><c:out value="${category.slug}" /></td>
                        <td>
                            <form action="<c:url value=''><c:param name='action' value='deleteCategory' /></c:url>" method="post">
                                <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
                                <input type="hidden" name="id" value="<c:out value='${category.id}' />">
                                <button type="submit" class="button button-small"><fmt:message key='blog.delete' /></button>
                            </form>
                        </td>
                    </tr>
                </c:forEach>
            </tbody>
        </table>
        </div>
        <h2 class="section-title"><fmt:message key="blog.admin.newcategory" /></h2>
        <form class="inline-fields" action="<c:url value=''><c:param name='action' value='createCategory' /></c:url>" method="post">
            <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
            <label for="newCategory"><fmt:message key="blog.title" /> <span class="required-mark" aria-hidden="true">(<fmt:message key="blog.required" />)</span></label>
            <input type="text" id="newCategory" name="title" maxlength="75" required>
            <button type="submit" class="button button-small"><fmt:message key='blog.admin.create' /></button>
        </form>
    </div>
</template:base>

<%-- The admin's categories (AdminCategoriesAction). Request attributes: categories (every category,
     in id order) and notice (after an admin action). Every change is a POST form with the CSRF token. --%>
<fmt:message key="blog.admin.categories" var="adminTitle" />
<template:base htmlTitle="${adminTitle}">
    <div class="admin">
        <%@ include file="/WEB-INF/fragment/adminNav.jspf" %>
        <h2 class="post-title"><c:out value="${adminTitle}" /></h2>
        <%@ include file="/WEB-INF/fragment/notice.jspf" %>
        <p class="form-hint"><fmt:message key="blog.admin.categoryhint" /></p>
        <table class="admin-table">
            <thead>
                <tr>
                    <th><fmt:message key="blog.admin.shownas" /></th>
                    <th><fmt:message key="blog.title" /></th>
                    <th><fmt:message key="blog.admin.slug" /></th>
                    <th></th>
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
                                <input type="submit" value="<fmt:message key='blog.admin.rename' />">
                            </form>
                        </td>
                        <td><c:out value="${category.slug}" /></td>
                        <td>
                            <form action="<c:url value=''><c:param name='action' value='deleteCategory' /></c:url>" method="post">
                                <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
                                <input type="hidden" name="id" value="<c:out value='${category.id}' />">
                                <input type="submit" value="<fmt:message key='blog.delete' />">
                            </form>
                        </td>
                    </tr>
                </c:forEach>
            </tbody>
        </table>
        <h3><fmt:message key="blog.admin.newcategory" /></h3>
        <form action="<c:url value=''><c:param name='action' value='createCategory' /></c:url>" method="post">
            <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
            <input type="text" name="title" maxlength="75" required aria-label="<fmt:message key='blog.title' />" placeholder="<fmt:message key='blog.title' />">
            <input type="submit" value="<fmt:message key='blog.admin.create' />">
        </form>
    </div>
</template:base>

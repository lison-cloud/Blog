<%-- The admin's list of users (AdminUsersAction). Request attributes: users (dto.UserSummary of this
     page), listPage (the dto.Page, for the pagination links) and notice (after an admin action). Every
     change is a POST form with the CSRF token, which carries the page number to come back to. --%>
<fmt:message key="blog.admin.users" var="adminTitle" />
<template:base htmlTitle="${adminTitle}">
    <div class="admin">
        <%@ include file="/WEB-INF/fragment/adminNav.jspf" %>
        <h2 class="post-title"><c:out value="${adminTitle}" /></h2>
        <%@ include file="/WEB-INF/fragment/notice.jspf" %>
        <table class="admin-table">
            <thead>
                <tr>
                    <th><fmt:message key="blog.userLogin" /></th>
                    <th><fmt:message key="blog.email" /></th>
                    <th><fmt:message key="blog.admin.role" /></th>
                    <th><fmt:message key="blog.admin.registered" /></th>
                    <th><fmt:message key="blog.posts" /></th>
                    <th><fmt:message key="blog.comments" /></th>
                </tr>
            </thead>
            <tbody>
                <c:forEach items="${users}" var="listed">
                    <tr>
                        <td><a href="<c:url value=''>
                                <c:param name='action' value='userProfile' />
                                <c:param name='userLogin' value='${listed.login}' />
                                </c:url>" class="user-login-link"><c:out value="${listed.login}" /></a></td>
                        <td><c:out value="${listed.email}" /></td>
                        <td><fmt:message key="blog.role.${listed.role}" /></td>
                        <td><c:if test="${not empty listed.registeredAt}"><format:date value="${listed.registeredAt}" /></c:if></td>
                        <td><c:out value="${listed.posts}" /></td>
                        <td><c:out value="${listed.comments}" /></td>
                    </tr>
                </c:forEach>
            </tbody>
        </table>
        <%@ include file="/WEB-INF/fragment/pagination.jspf" %>
    </div>
</template:base>

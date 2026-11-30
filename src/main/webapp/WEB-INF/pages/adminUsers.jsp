<%-- The admin's list of users (AdminUsersAction). Request attributes: users (dto.UserSummary of this
     page), listPage (the dto.Page, for the pagination links) and notice (after an admin action). Every
     change is a POST form with the CSRF token, which carries the page number to come back to. --%>
<fmt:message key="blog.admin.users" var="adminTitle" />
<template:base htmlTitle="${adminTitle}">
    <div class="admin">
        <%@ include file="/WEB-INF/fragment/adminNav.jspf" %>
        <h1 class="page-title"><c:out value="${adminTitle}" /></h1>
        <%@ include file="/WEB-INF/fragment/notice.jspf" %>
        <div class="table-scroll" role="region" aria-label="<c:out value='${adminTitle}' />" tabindex="0">
        <table class="admin-table">
            <thead>
                <tr>
                    <th><fmt:message key="blog.userLogin" /></th>
                    <th><fmt:message key="blog.email" /></th>
                    <th><fmt:message key="blog.admin.role" /></th>
                    <th><fmt:message key="blog.admin.registered" /></th>
                    <th><fmt:message key="blog.posts" /></th>
                    <th><fmt:message key="blog.comments" /></th>
                    <th><span class="visually-hidden"><fmt:message key="blog.admin.actions" /></span></th>
                </tr>
            </thead>
            <tbody>
                <c:forEach items="${users}" var="listed">
                    <%-- each row's controls name their user (review B13) --%>
                    <fmt:message key="blog.a11y.roleof" var="roleLabel"><fmt:param value="${listed.login}" /></fmt:message>
                    <fmt:message key="blog.a11y.changerole" var="changeRoleLabel"><fmt:param value="${listed.login}" /></fmt:message>
                    <fmt:message key="blog.a11y.resetpassword" var="resetLabel"><fmt:param value="${listed.login}" /></fmt:message>
                    <fmt:message key="blog.a11y.deleteuser" var="deleteUserLabel"><fmt:param value="${listed.login}" /></fmt:message>
                    <tr>
                        <td><a href="<c:url value=''>
                                <c:param name='action' value='userProfile' />
                                <c:param name='userLogin' value='${listed.login}' />
                                </c:url>" class="user-login-link"><c:out value="${listed.login}" /></a></td>
                        <td><c:out value="${listed.email}" /></td>
                        <td>
                            <c:choose>
                                <%-- one's own role cannot be changed here (the service refuses it too) --%>
                                <c:when test="${listed.id == account.id}"><fmt:message key="blog.role.${listed.role}" /></c:when>
                                <c:otherwise>
                                    <form action="<c:url value=''><c:param name='action' value='changeRole' /></c:url>" method="post">
                                        <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
                                        <input type="hidden" name="userId" value="<c:out value='${listed.id}' />">
                                        <input type="hidden" name="page" value="<c:out value='${listPage.number}' />">
                                        <select name="role" aria-label="<c:out value='${roleLabel}' />">
                                            <option value="user" ${listed.role == 'user' ? 'selected' : ''}><fmt:message key="blog.role.user" /></option>
                                            <option value="writer" ${listed.role == 'writer' ? 'selected' : ''}><fmt:message key="blog.role.writer" /></option>
                                            <option value="admin" ${listed.role == 'admin' ? 'selected' : ''}><fmt:message key="blog.role.admin" /></option>
                                        </select>
                                        <button type="submit" class="button button-small" aria-label="<c:out value='${changeRoleLabel}' />"><fmt:message key='blog.admin.changerole' /></button>
                                    </form>
                                </c:otherwise>
                            </c:choose>
                        </td>
                        <td><c:if test="${not empty listed.registeredAt}"><format:date value="${listed.registeredAt}" /></c:if></td>
                        <td><c:out value="${listed.posts}" /></td>
                        <td><c:out value="${listed.comments}" /></td>
                        <td>
                            <c:if test="${listed.id != account.id}">
                                <form action="<c:url value=''><c:param name='action' value='resetPassword' /></c:url>" method="post">
                                    <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
                                    <input type="hidden" name="userId" value="<c:out value='${listed.id}' />">
                                    <input type="hidden" name="page" value="<c:out value='${listPage.number}' />">
                                    <button type="submit" class="button button-small" aria-label="<c:out value='${resetLabel}' />"><fmt:message key='blog.admin.resetpassword' /></button>
                                </form>
                                <%-- offered for everyone: for a user with content the refusal explains what to do --%>
                                <form action="<c:url value=''><c:param name='action' value='deleteUser' /></c:url>" method="post">
                                    <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
                                    <input type="hidden" name="userId" value="<c:out value='${listed.id}' />">
                                    <input type="hidden" name="page" value="<c:out value='${listPage.number}' />">
                                    <button type="submit" class="button button-small" aria-label="<c:out value='${deleteUserLabel}' />"><fmt:message key='blog.delete' /></button>
                                </form>
                            </c:if>
                        </td>
                    </tr>
                </c:forEach>
            </tbody>
        </table>
        </div>
        <%@ include file="/WEB-INF/fragment/pagination.jspf" %>
    </div>
</template:base>

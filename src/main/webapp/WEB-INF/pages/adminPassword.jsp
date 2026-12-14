<%-- The temporary password an admin has just set for a user (ResetPasswordAction), shown this once.
     Request attributes: resetLogin, temporaryPassword, backPage (the page of the list to go back to). --%>
<fmt:message key="blog.admin.resetpassword" var="resetTitle" />
<template:base htmlTitle="${resetTitle}">
    <div class="admin">
        <%@ include file="/WEB-INF/fragment/adminNav.jspf" %>
        <h1 class="page-title"><c:out value="${resetTitle}" /></h1>
        <p><fmt:message key="blog.admin.passwordreset"><fmt:param><c:out value="${resetLogin}" /></fmt:param></fmt:message></p>
        <div class="temporary-password"><c:out value="${temporaryPassword}" /></div>
        <p><fmt:message key="blog.admin.passwordonce" /></p>
        <a href="<c:url value='/controller'>
            <c:param name='action' value='adminUsers' />
            <c:if test="${backPage > 1}"><c:param name='page' value='${backPage}' /></c:if>
            </c:url>" class="post-manage-link"><fmt:message key="blog.admin.backtousers" /></a>
    </div>
</template:base>

<%-- The admin's list of requests to become a writer that wait (AdminWriterRequestsAction, S15).
     Request attributes: requests (dto.WriterRequest of this page, oldest first, with the member's
     login and the numbers of their posts and comments), listPage (the dto.Page, for the pagination
     links) and notice (after a decision). Approve and Decline are POST forms with the CSRF token that
     carry the page to come back to; Decline takes an optional reason, which the member sees. Every
     row's controls name their member (review B13). The note is plain text (blog:paragraphs). --%>
<fmt:message key="blog.admin.writerrequests" var="adminTitle" />
<template:base htmlTitle="${adminTitle}">
    <div class="admin">
        <%@ include file="/WEB-INF/fragment/adminNav.jspf" %>
        <h1 class="page-title"><c:out value="${adminTitle}" /></h1>
        <%@ include file="/WEB-INF/fragment/notice.jspf" %>
        <p class="admin-intro"><fmt:message key="blog.writerrequest.adminintro" /></p>
        <c:choose>
            <c:when test="${empty requests}">
                <p class="empty-state card"><fmt:message key="blog.writerrequest.empty" /></p>
            </c:when>
            <c:otherwise>
                <div class="table-scroll" role="region" aria-label="<c:out value='${adminTitle}' />" tabindex="0">
                <table class="admin-table">
                    <thead>
                        <tr>
                            <th><fmt:message key="blog.userLogin" /></th>
                            <th><fmt:message key="blog.writerrequest.notecolumn" /></th>
                            <th><fmt:message key="blog.writerrequest.date" /></th>
                            <th><fmt:message key="blog.posts" /></th>
                            <th><fmt:message key="blog.comments" /></th>
                            <th><span class="visually-hidden"><fmt:message key="blog.admin.actions" /></span></th>
                        </tr>
                    </thead>
                    <tbody>
                        <c:forEach items="${requests}" var="listed">
                            <fmt:message key="blog.a11y.approverequest" var="approveLabel"><fmt:param value="${listed.userLogin}" /></fmt:message>
                            <fmt:message key="blog.a11y.declinereason" var="reasonLabel"><fmt:param value="${listed.userLogin}" /></fmt:message>
                            <fmt:message key="blog.a11y.declinerequest" var="declineLabel"><fmt:param value="${listed.userLogin}" /></fmt:message>
                            <tr>
                                <td><a href="<c:url value='${blog:authorPath(listed.userLogin)}' />" class="user-login-link"><c:out value="${listed.userLogin}" /></a></td>
                                <td class="request-note">${blog:paragraphs(listed.note)}</td>
                                <td><format:date value="${listed.createdAt}" /></td>
                                <td><c:out value="${listed.posts}" /></td>
                                <td><c:out value="${listed.comments}" /></td>
                                <td>
                                    <form action="<c:url value='/controller'><c:param name='action' value='approveWriterRequest' /></c:url>" method="post">
                                        <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
                                        <input type="hidden" name="id" value="<c:out value='${listed.id}' />">
                                        <input type="hidden" name="page" value="<c:out value='${listPage.number}' />">
                                        <button type="submit" class="button button-small" aria-label="<c:out value='${approveLabel}' />"><fmt:message key="blog.writerrequest.approve" /></button>
                                    </form>
                                    <form action="<c:url value='/controller'><c:param name='action' value='declineWriterRequest' /></c:url>" method="post">
                                        <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
                                        <input type="hidden" name="id" value="<c:out value='${listed.id}' />">
                                        <input type="hidden" name="page" value="<c:out value='${listPage.number}' />">
                                        <input type="text" name="reason" maxlength="300" placeholder="<fmt:message key='blog.writerrequest.reasonplaceholder' />" aria-label="<c:out value='${reasonLabel}' />">
                                        <button type="submit" class="button button-small" aria-label="<c:out value='${declineLabel}' />"><fmt:message key="blog.writerrequest.decline" /></button>
                                    </form>
                                </td>
                            </tr>
                        </c:forEach>
                    </tbody>
                </table>
                </div>
            </c:otherwise>
        </c:choose>
        <%@ include file="/WEB-INF/fragment/pagination.jspf" %>
    </div>
</template:base>

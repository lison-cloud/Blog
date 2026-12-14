<%-- The logged-in member's "Become a writer" page (WriterRequestAction, S15). Request attributes:
     writerRequest (the newest dto.WriterRequest, if any), mayAsk (a member with the role user and no
     waiting request), notice (after sending one), and writerrequest_failure, failure_message and
     noteText after a refused note, which is shown again and announced. The note and the admin's
     reason are plain text (blog:paragraphs escapes them). --%>
<fmt:message key="blog.writerrequest.title" var="requestTitle" />
<template:base htmlTitle="${requestTitle}">
    <div class="settings">
        <h1 class="page-title"><c:out value="${requestTitle}" /></h1>
        <%@ include file="/WEB-INF/fragment/notice.jspf" %>
        <p><fmt:message key="blog.writerrequest.intro" /></p>

        <c:if test="${not empty writerRequest}">
            <section class="card writer-request" aria-labelledby="request-heading">
                <h2 id="request-heading" class="section-title"><fmt:message key="blog.writerrequest.yours" /></h2>
                <p class="writer-request-status">
                    <span class="post-draft request-${writerRequest.status}"><fmt:message key="blog.writerrequest.status.${writerRequest.status}" /></span>
                    ${' '}<fmt:message key="blog.writerrequest.date" />${' '}<format:date value="${writerRequest.createdAt}" />
                    <c:if test="${not empty writerRequest.decidedAt}">
                        ${' '}<fmt:message key="blog.writerrequest.decided" />${' '}<format:date value="${writerRequest.decidedAt}" />
                    </c:if>
                </p>
                <c:choose>
                    <c:when test="${writerRequest.approved}"><p><fmt:message key="blog.writerrequest.approvedtext" /></p></c:when>
                    <c:when test="${writerRequest.declined and not empty writerRequest.reason}">
                        <h3 class="writer-request-label"><fmt:message key="blog.writerrequest.reason" /></h3>
                        <div class="user-bio">${blog:paragraphs(writerRequest.reason)}</div>
                    </c:when>
                    <c:when test="${writerRequest.declined}"><p><fmt:message key="blog.writerrequest.noreason" /></p></c:when>
                    <c:otherwise><p><fmt:message key="blog.writerrequest.waitingtext" /></p></c:otherwise>
                </c:choose>
                <h3 class="writer-request-label"><fmt:message key="blog.writerrequest.yournote" /></h3>
                <div class="user-bio">${blog:paragraphs(writerRequest.note)}</div>
            </section>
        </c:if>

        <c:choose>
            <c:when test="${mayAsk}">
                <section class="card" aria-labelledby="ask-heading">
                    <h2 id="ask-heading" class="section-title"><fmt:message key="${empty writerRequest ? 'blog.writerrequest.ask' : 'blog.writerrequest.askagain'}" /></h2>
                    <c:if test="${writerrequest_failure}">
                        <p id="writerrequest-error" class="form-failure-content" role="alert"><fmt:message key="${failure_message}" /></p>
                    </c:if>
                    <form class="stacked-form" action="<c:url value='/controller'><c:param name='action' value='sendWriterRequest' /></c:url>" method="post">
                        <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
                        <div class="form-field">
                            <label for="note"><fmt:message key="blog.writerrequest.note" /> <span class="required-mark" aria-hidden="true">(<fmt:message key="blog.required" />)</span></label>
                            <textarea id="note" name="note" rows="6" maxlength="500" required aria-describedby="note-hint${writerrequest_failure ? ' writerrequest-error' : ''}"
                                      ${writerrequest_failure ? 'aria-invalid="true"' : ''}><c:out value="${noteText}" /></textarea>
                            <p id="note-hint" class="form-hint"><fmt:message key="blog.writerrequest.notehint" /></p>
                        </div>
                        <button type="submit" class="button button-primary"><fmt:message key="blog.writerrequest.send" /></button>
                    </form>
                </section>
            </c:when>
            <c:when test="${account.writer}">
                <p class="card"><fmt:message key="blog.writerrequest.writer" />${' '}<a href="<c:url value='/controller'><c:param name='action' value='writePost' /></c:url>"><fmt:message key="blog.wpost" /></a></p>
            </c:when>
        </c:choose>
    </div>
</template:base>

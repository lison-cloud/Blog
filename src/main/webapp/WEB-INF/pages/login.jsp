<%@ include file="/WEB-INF/fragment/base.jspf" %>
<%-- The log-in page (LoginAction): a card of its own, without the layout. Request attributes after a
     refused log-in: login_failure and failure_message, announced and tied to both fields. --%>
<fmt:message key="blog.login" var="pageTitle" />
<!DOCTYPE html>
<html lang="${pageLang}">
    <head>
        <%@ include file="/WEB-INF/fragment/head.jspf" %>
        <link rel="stylesheet" href="<c:url value='/css/login.css' />">
    </head>
    <body class="form-page">
        <%@ include file="/WEB-INF/fragment/skipLink.jspf" %>
        <main id="main" class="form-card" tabindex="-1">
            <div class="form-card-top">
                <h1 class="form-title"><c:out value="${pageTitle}" /></h1>
                <%@ include file="/WEB-INF/fragment/language.jspf" %>
            </div>
            <c:if test="${login_failure}">
                <p id="login-error" class="form-failure-content" role="alert"><fmt:message key="${failure_message}" /></p>
            </c:if>
            <form class="stacked-form" action="<c:url value='/controller'><c:param name='action' value='login' /></c:url>" method="post">
                <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
                <div class="form-field">
                    <label for="email"><fmt:message key="blog.email" /> <span class="required-mark" aria-hidden="true">(<fmt:message key="blog.required" />)</span></label>
                    <input type="email" id="email" name="email" value="<c:out value='${param.email}' />" autocomplete="email" required
                           ${login_failure ? 'aria-invalid="true" aria-describedby="login-error"' : ''}>
                </div>
                <div class="form-field">
                    <label for="passwd"><fmt:message key="blog.passwd" /> <span class="required-mark" aria-hidden="true">(<fmt:message key="blog.required" />)</span></label>
                    <input type="password" id="passwd" name="password" autocomplete="current-password" required
                           ${login_failure ? 'aria-invalid="true" aria-describedby="login-error"' : ''}>
                </div>
                <button type="submit" class="button button-primary button-wide"><fmt:message key="blog.login" /></button>
            </form>
            <div class="form-card-bottom">
                <p><fmt:message key="blog.notregistered" />${' '}<a href="<c:url value='/controller'><c:param name='action' value='signUp' /></c:url>"><fmt:message key="blog.accountcreate" /></a></p>
                <p><a href="<c:url value='${blog:homePath()}' />"><fmt:message key="blog.tohome" /></a></p>
            </div>
        </main>
    </body>
</html>

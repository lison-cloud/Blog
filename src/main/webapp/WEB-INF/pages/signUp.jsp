<%@ include file="/WEB-INF/fragment/base.jspf" %>
<%-- The sign-up page (SignUpAction): a card of its own, without the layout. Request attributes after a
     refused sign-up: signup_failure and failure_message, announced and tied to the fields it is
     about; the typed email and login come back (param), the passwords never. --%>
<fmt:message key="blog.signup" var="pageTitle" />
<c:set var="invalid" value="${signup_failure and failure_message == 'blog.signupinvalid'}" />
<c:set var="emailError" value="${invalid or (signup_failure and failure_message == 'blog.emailtaken')}" />
<c:set var="loginError" value="${invalid or (signup_failure and failure_message == 'blog.logintaken')}" />
<c:set var="repeatError" value="${signup_failure and failure_message == 'blog.passwordmismatch'}" />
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
            <c:if test="${signup_failure}">
                <p id="signup-error" class="form-failure-content" role="alert"><fmt:message key="${failure_message}" /></p>
            </c:if>
            <form class="stacked-form" action="<c:url value='/controller'><c:param name='action' value='signUp' /></c:url>" method="post">
                <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
                <div class="form-field">
                    <label for="email"><fmt:message key="blog.email" /> <span class="required-mark" aria-hidden="true">(<fmt:message key="blog.required" />)</span></label>
                    <input type="email" id="email" name="email" maxlength="50" value="<c:out value='${param.email}' />" autocomplete="email" required
                           ${emailError ? 'aria-invalid="true" aria-describedby="signup-error"' : ''}>
                </div>
                <div class="form-field">
                    <label for="login"><fmt:message key="blog.userLogin" /> <span class="required-mark" aria-hidden="true">(<fmt:message key="blog.required" />)</span></label>
                    <input type="text" id="login" name="login" maxlength="50" value="<c:out value='${param.login}' />" autocomplete="username" required
                           ${loginError ? 'aria-invalid="true" aria-describedby="signup-error"' : ''}>
                </div>
                <div class="form-field">
                    <label for="passwd"><fmt:message key="blog.passwd" /> <span class="required-mark" aria-hidden="true">(<fmt:message key="blog.required" />)</span></label>
                    <input type="password" id="passwd" name="password" autocomplete="new-password" required
                           ${invalid ? 'aria-invalid="true" aria-describedby="signup-error"' : ''}>
                </div>
                <div class="form-field">
                    <label for="passwordRepeat"><fmt:message key="blog.passwdrepeat" /> <span class="required-mark" aria-hidden="true">(<fmt:message key="blog.required" />)</span></label>
                    <input type="password" id="passwordRepeat" name="passwordRepeat" autocomplete="new-password" required
                           ${repeatError ? 'aria-invalid="true" aria-describedby="signup-error"' : ''}>
                </div>
                <button type="submit" class="button button-primary button-wide"><fmt:message key="blog.signup" /></button>
            </form>
            <%-- not a dead end: back to log-in or to the blog --%>
            <div class="form-card-bottom">
                <p><fmt:message key="blog.haveaccount" />${' '}<a href="<c:url value='/controller'><c:param name='action' value='login' /></c:url>"><fmt:message key="blog.login" /></a></p>
                <p><a href="<c:url value='${blog:homePath()}' />"><fmt:message key="blog.tohome" /></a></p>
            </div>
        </main>
    </body>
</html>

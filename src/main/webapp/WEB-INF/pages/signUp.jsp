<%@ include file="/WEB-INF/fragment/base.jspf" %>

    <!DOCTYPE html>
    <html lang="${pageLang}">


    <head>

        <title>
            <fmt:message key="blog.signup" />
        </title>
        <%@ include file="/WEB-INF/fragment/style.jspf" %>
        <%@ include file="/WEB-INF/fragment/feedLink.jspf" %>
        <link rel="stylesheet" href="css/login.css">
    </head>

    <body>
        <div class="wrapper">
            <div class="container">
                <div class="form-container">
                    <div class="form-container-title">
                        <div class="form-language">
                            <%@ include file="/WEB-INF/fragment/language.jspf" %>
                        </div>
                        <span class="form-title">
                            <fmt:message key="blog.signup" />
                        </span>
                    </div>
                    <form action="<c:url value='' ><c:param name='action' value='signUp' /></c:url>" method="post">
                        <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
                        <label for="email"><fmt:message key="blog.email" /></label>
                        <input type="email" id="email" name="email" value="<c:out value='${param.email}' />" placeholder="<fmt:message key='blog.email' />" required>
                        <label for="login"><fmt:message key="blog.userLogin" /></label>
                        <input type="text" id="login" name="login" value="<c:out value='${param.login}' />" placeholder="<fmt:message key='blog.userLogin' />" required>
                        <label for="passwd">
                            <fmt:message key="blog.passwd" />
                        </label>
                        <input type="password" id="passwd" name="password" placeholder="<fmt:message key='blog.passwd' />" required>
                        <label for="passwordRepeat"><fmt:message key="blog.passwdrepeat" /></label>
                        <input type="password" id="passwordRepeat" name="passwordRepeat" placeholder="<fmt:message key='blog.passwdrepeat' />" required>
                        <c:if test="${signup_failure}">
                            <div class="form-failure-content">
                                <fmt:message key="${failure_message}" />
                            </div>
                        </c:if>
                        <input type="submit" value="<fmt:message key='blog.signup' />">
                    </form>
                    <%-- not a dead end: back to log-in or to the blog --%>
                    <div class="form-container-bottom">
                        <fmt:message key="blog.haveaccount" />
                        <a href="<c:url value='' ><c:param name='action' value='login' /></c:url>">
                            <fmt:message key="blog.login" />
                        </a>
                        <p><a href="<c:url value='/' />"><fmt:message key="blog.tohome" /></a></p>
                    </div>
                </div>
            </div>
        </div>

    </html>
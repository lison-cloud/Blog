<%@ include file="/WEB-INF/fragment/base.jspf" %>

    <!DOCTYPE html>
    <html lang="${pageLang}">


    <head>
        <title>
            <fmt:message key="blog.login" />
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
                            <fmt:message key="blog.login" />
                        </span>
                    </div>
                    <form action="<c:url value='' ><c:param name='action' value='login' /></c:url>" method="post">
                        <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
                        <label for="email"><fmt:message key="blog.email" /></label>
                        <input type="email" id="email" name="email" placeholder="<fmt:message key='blog.email' />" required>
                        <label for="passwd">
                            <fmt:message key="blog.passwd" />
                        </label>
                        <input type="password" id="passwd" name="password" placeholder="<fmt:message key='blog.passwd' />" required>
                        <c:if test="${login_failure}">
                            <div class="form-failure-content">
                                <fmt:message key="${failure_message}" />
                            </div>
                        </c:if>
                        <input type="submit" value="<fmt:message key='blog.login'/>">
                    </form>
                    <div class="form-container-bottom">
                        <fmt:message key="blog.notregistered" />
                        <a href="<c:url value='' ><c:param name='action' value='signUp' /></c:url>">
                            <fmt:message key="blog.accountcreate" />
                        </a>
                        <p><a href="<c:url value='/' />"><fmt:message key="blog.tohome" /></a></p>
                    </div>
                </div>
            </div>
        </div>

    </html>
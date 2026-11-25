<%@ tag body-content="scriptless" trimDirectiveWhitespaces="true" %>
<%@ attribute name="htmlTitle" type="java.lang.String" rtexprvalue="true"
              required="true" %>
<%@ include file="/WEB-INF/fragment/base.jspf" %>

<!DOCTYPE html>
<html lang="${pageLang}">
    <head>
        <title><c:out value="${fn:trim(htmlTitle)}" /></title>
        <%@ include file="/WEB-INF/fragment/style.jspf" %>
        <%@ include file="/WEB-INF/fragment/feedLink.jspf" %>
    </head>
    <body>
    <%@ include file="/WEB-INF/fragment/header.jspf" %>
        <div class="content">
            <%@ include file="/WEB-INF/fragment/navbar.jspf" %>
                <div class="content-top base-content-width">
                    <div class="content-wrapper">
                        <jsp:doBody />
                    </div>
                </div>
        </div>
        <div class="footer">
            <div class="footer-title base-content-width">
                <h1><a href="<c:url value='/' />" class="title-link"><fmt:message key="blog.name" /></a></h1>
                <a href="<c:url value='/controller'><c:param name='action' value='rss' /></c:url>" class="footer-rss" type="application/rss+xml"><fmt:message key="blog.rss" /></a>
            </div>
        </div>
    </body>
</html>
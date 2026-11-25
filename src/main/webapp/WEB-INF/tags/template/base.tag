<%@ tag body-content="scriptless" trimDirectiveWhitespaces="true" %>
<%@ attribute name="htmlTitle" type="java.lang.String" rtexprvalue="true"
              required="true" %>
<%@ include file="/WEB-INF/fragment/base.jspf" %>
<%-- The layout of every page but log-in and sign-up: skip link, header (banner), navbar (nav), the
     page's content in <main id="main">, footer (contentinfo). htmlTitle is the page's own name, shown
     in the window's title before the blog's name; the page prints its one <h1> itself. --%>
<c:set var="pageTitle" value="${fn:trim(htmlTitle)}" />
<!DOCTYPE html>
<html lang="${pageLang}">
    <head>
        <%@ include file="/WEB-INF/fragment/head.jspf" %>
    </head>
    <body>
        <%@ include file="/WEB-INF/fragment/skipLink.jspf" %>
        <%@ include file="/WEB-INF/fragment/header.jspf" %>
        <%@ include file="/WEB-INF/fragment/navbar.jspf" %>
        <main id="main" class="container site-main" tabindex="-1">
            <jsp:doBody />
        </main>
        <footer class="site-footer">
            <div class="container footer-bar">
                <a href="<c:url value='/' />" class="footer-name"><fmt:message key="blog.name" /></a>
                <a href="<c:url value='/controller'><c:param name='action' value='rss' /></c:url>" class="footer-rss" type="application/rss+xml"><fmt:message key="blog.rss" /></a>
            </div>
        </footer>
    </body>
</html>

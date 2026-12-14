<%@ tag body-content="scriptless" trimDirectiveWhitespaces="true" %>
<%@ attribute name="htmlTitle" type="java.lang.String" rtexprvalue="true"
              required="true" %>
<%-- optional: what fragment/meta.jspf says of the page; a post sets them, every other page has the
     defaults (the blog's description, the address asked for, type "website") --%>
<%@ attribute name="metaDescription" type="java.lang.String" rtexprvalue="true" required="false" %>
<%@ attribute name="metaCanonical" type="java.lang.String" rtexprvalue="true" required="false" %>
<%@ attribute name="metaType" type="java.lang.String" rtexprvalue="true" required="false" %>
<%@ attribute name="metaPublished" type="java.util.Date" rtexprvalue="true" required="false" %>
<%@ attribute name="metaModified" type="java.util.Date" rtexprvalue="true" required="false" %>
<%@ attribute name="metaSection" type="java.lang.String" rtexprvalue="true" required="false" %>
<%-- the language of the page's content for og:locale when it is not the page's (a post's, S9) --%>
<%@ attribute name="metaLocale" type="java.lang.String" rtexprvalue="true" required="false" %>
<%@ include file="/WEB-INF/fragment/base.jspf" %>
<%-- The layout of every page but log-in and sign-up: skip link, header (banner), navbar (nav), the
     page's content in <main id="main">, on a reading page the sidebar (complementary), footer
     (contentinfo). htmlTitle is the page's own name, shown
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
        <c:choose>
            <%-- a reading page: the sidebar (fragment/sidebar.jspf) after the content, beside it on a wide screen --%>
            <c:when test="${not empty sidebar}">
                <div class="container page-columns">
                    <main id="main" class="site-main" tabindex="-1">
                        <jsp:doBody />
                    </main>
                    <%@ include file="/WEB-INF/fragment/sidebar.jspf" %>
                </div>
            </c:when>
            <c:otherwise>
                <main id="main" class="container site-main" tabindex="-1">
                    <jsp:doBody />
                </main>
            </c:otherwise>
        </c:choose>
        <footer class="site-footer">
            <div class="container footer-bar">
                <a href="<c:url value='${blog:homePath()}' />" class="footer-name"><fmt:message key="blog.name" /></a>
                <ul class="footer-links">
                    <li><a href="<c:url value='${blog:aboutPath()}' />" class="footer-link" ${fn:toLowerCase(param.action) == 'about' ? 'aria-current="page"' : ''}><fmt:message key="blog.about" /></a></li>
                    <li><a href="<c:url value='${blog:feedPath()}' />" class="footer-rss" type="application/rss+xml"><fmt:message key="blog.rss" /></a></li>
                </ul>
                <%-- the licence of the posts and comments (owner's decision, 2026-12-07): a plain link to the licence's
                     summary in the page's language, nothing loaded from creativecommons.org --%>
                <fmt:message key="blog.licence.url" var="licenceUrl" />
                <p class="footer-licence"><fmt:message key="blog.licence" />${' '}<a href="<c:out value='${licenceUrl}' />" rel="license" class="footer-link"><fmt:message key="blog.licence.name" /></a></p>
            </div>
        </footer>
    </body>
</html>

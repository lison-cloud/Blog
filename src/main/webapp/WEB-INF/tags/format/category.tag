<%@ tag body-content="empty" trimDirectiveWhitespaces="true" %>
<%@ attribute name="category" type="by.bsuir.blog.dto.Category" required="true" rtexprvalue="true" %>
<%@ include file="/WEB-INF/fragment/base.jspf" %>
<%-- A category's name in the reader's language: the message blog.category.<slug> if the bundles have
     one (the navbar uses the same keys), else the title stored in the database, which has one
     language only. --%>
<fmt:message key="blog.category.${category.slug}" var="translated" />
<c:out value="${fn:startsWith(translated, '???') ? category.title : translated}" />

<%@ tag body-content="empty" trimDirectiveWhitespaces="true" %>
<%@ attribute name="category" type="by.bsuir.blog.dto.Category" required="true" rtexprvalue="true" %>
<%@ include file="/WEB-INF/fragment/base.jspf" %>
<%-- A category's name in the reader's language: its Russian title on a Russian page, else its English
     one (Category.titleIn); both are stored in the database and edited in the admin area. --%>
<c:out value="${category.titleIn(pageLang)}" />

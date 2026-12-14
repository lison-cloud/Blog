<%@ tag body-content="empty" trimDirectiveWhitespaces="true" %>
<%@ attribute name="value" type="java.util.Date" required="true" rtexprvalue="true" %>
<%@ include file="/WEB-INF/fragment/base.jspf" %>
<%-- A date and time for the reader's language (the session's lang), e.g. "November 25, 2026, 2:03 PM
     UTC" or "25 ноября 2026 г., 14:03 UTC"; nothing for a null value. The database keeps DATETIME
     values in UTC (the JDBC URL sets connectionTimeZone=UTC), so they are shown in UTC, whatever the
     server's time zone, and the zone is printed after them (${' '} keeps the space, which trimDirectiveWhitespaces would drop). Use this tag for every date in the views. --%>
<c:set var="zone" value="UTC" />
<c:if test="${not empty value}">
    <time datetime="<fmt:formatDate value='${value}' pattern="yyyy-MM-dd'T'HH:mm'Z'" timeZone='${zone}' />"><fmt:formatDate value="${value}" type="both" dateStyle="long" timeStyle="short" timeZone="${zone}" />${' '}<fmt:formatDate value="${value}" pattern="z" timeZone="${zone}" /></time>
</c:if>

<%-- The tag index (TagIndexAction). Request attribute: tags, a list of dto.TagCount (title and the
     number of visible posts), by title. --%>
<fmt:message key="blog.tags" var="tagsTitle" />
<template:base htmlTitle="${tagsTitle}">
    <div class="tag-index">
        <h2 class="post-title"><c:out value="${tagsTitle}" /></h2>
        <c:choose>
            <c:when test="${empty tags}">
                <p><fmt:message key="blog.notags" /></p>
            </c:when>
            <c:otherwise>
                <ul class="tag-index-list">
                    <c:forEach items="${tags}" var="tag">
                        <li>
                            <a href="<c:url value=''>
                                <c:param name='action' value='relatedPost' />
                                <c:param name='tag' value='${tag.title}' />
                                </c:url>" class="post-tag-link"><c:out value="${tag.title}" /></a>${' '}
                            <span class="tag-index-count"><fmt:message key="blog.postcount"><fmt:param value="${tag.posts}" /></fmt:message></span>
                        </li>
                    </c:forEach>
                </ul>
            </c:otherwise>
        </c:choose>
    </div>
</template:base>

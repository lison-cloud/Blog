<template:base htmlTitle="${post.title}">
    <div class="post">
                <div class="post-content">
                    <div class="post-content-meta">
                        <div class="meta-info">
                            <span class="meta-info-user">
                                <a href="<c:url value=''>
                                        <c:param name='action' value='userProfile' />
                                        <c:param name='userLogin' value='${post.userLogin}' />
                                        </c:url>" class="user-login-link">
                                    <c:out value="${post.userLogin}" />
                                </a>
                            </span>
                            <span class="meta-info-time">
                                <c:choose>
                                    <c:when test="${post.published}"><format:date value="${post.publishedAt}" /></c:when>
                                    <c:otherwise><format:date value="${post.createdAt}" /></c:otherwise>
                                </c:choose>
                            </span>
                            <c:if test="${not post.published}">
                                <span class="post-draft"><fmt:message key="blog.draft" /></span>
                            </c:if>
                            <%-- published with a later date: listed only for its author and admins until then --%>
                            <c:if test="${post.scheduled}">
                                <span class="post-draft post-scheduled"><fmt:message key="blog.scheduled" /></span>
                            </c:if>
                        </div>
                    </div>
                    <div class="post-content-title">
                        <h2 class="post-title">
                            <c:out value="${post.title}" />
                        </h2>
                    </div>
                    <%-- Markdown, rendered with raw HTML escaped and unsafe links refused (view.Markdown) --%>
                    <div class="post-content-body post-markdown">
                        ${blog:markdown(post.content)}
                    </div>
                    <%-- Edit for the author; Delete for the author and admins. The actions check it again. --%>
                    <c:if test="${not empty account and (account.login == post.userLogin or account.admin)}">
                        <div class="post-manage">
                            <c:if test="${account.login == post.userLogin}">
                                <a href="<c:url value=''>
                                    <c:param name='action' value='editPost' />
                                    <c:param name='postSlug' value='${post.slug}' />
                                    </c:url>" class="post-manage-link"><fmt:message key="blog.edit" /></a>
                            </c:if>
                            <a href="<c:url value=''>
                                <c:param name='action' value='deletePost' />
                                <c:param name='postSlug' value='${post.slug}' />
                                </c:url>" class="post-manage-link"><fmt:message key="blog.delete" /></a>
                        </div>
                    </c:if>
                    <div class="post-content-footer">
                        <div class="post-content-tags">
                            <%@ include file="/WEB-INF/fragment/tag.jspf" %>
                        </div>
                        <div class="post-content-category">
                            <b><fmt:message key="blog.category" />:</b>
                            <span class="post-category">
                                <a href="<c:url value=''>
                                                            <c:param name='action' value='relatedPost' />
                                                            <c:param name='category' value='${post.category.slug}' />
                                                            </c:url>">
                                    <format:category category="${post.category}" />
                                </a>
                            </span>
                        </div>
                    </div>
                </div>
    </div>
    <div class="content-comment">
        <div class="write-comment">
            <c:choose>
                <c:when test="${empty account}">
                    <%-- back to this post after logging in (LoginAction keeps the target if it is safe) --%>
                    <c:url var="postTarget" value='/controller'>
                        <c:param name='action' value='postDetail' />
                        <c:param name='postSlug' value='${post.slug}' />
                    </c:url>
                    <p>
                        <a href="<c:url value=''><c:param name='action' value='login' /><c:param name='target' value='${postTarget}' /></c:url>"><fmt:message key='blog.cantwritecomment' /></a>
                    </p>
                </c:when>
                <c:otherwise>
                    <form action="<c:url value=''>
                        <c:param name='action' value='sendComment' />
                        <c:param name='postSlug' value='${post.slug}' />
                        </c:url>" method="post">
                        <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
                        <c:if test="${comment_failure}">
                            <div class="form-failure-content">
                                <fmt:message key="${failure_message}" />
                            </div>
                        </c:if>
                        <div class="comment-write-body" style="width: 100%;">
                            <textarea name="comment-content" placeholder="<fmt:message key='blog.commentplaceholder' />" required><c:out value="${commentText}" /></textarea>
                        </div>
                        <div class="comment-write-bottom" style="padding: 10px 0;">
                            <input type="submit" value="<fmt:message key='blog.send' />" style="padding: 10px 5px;">
                        </div>
                    </form>
                </c:otherwise>
            </c:choose>
        </div>
        <div class="content-comment-info">
            <fmt:message key="blog.comments" />: ${fn:length(post.comments)}
        </div>
        <div class="content-comment-list">
            <c:choose>
                <c:when test="${fn:length(post.comments)==0}">
                    <p><fmt:message key='blog.nocomment' /></p>
                </c:when>
                <c:otherwise>
                    <c:forEach items="${post.comments}" var="comment">
                        <%-- the id is the target of the links on the user's "Comments" tab --%>
                        <div class="comment" id="comment-<c:out value='${comment.id}' />">
                            <div class="comment-meta">
                                <div class="meta-info">
                                    <span class="meta-info-user">
                                        <a href="<c:url value=''>
                                                                    <c:param name='action' value='userProfile' />
                                                                    <c:param name='userLogin' value='${comment.userLogin}' />
                                                                    </c:url>" class="user-login-link">
                                            <c:out value="${comment.userLogin}" />
                                        </a>
                                    </span>
                                    <span class="meta-info-time">
                                        <format:date value="${comment.publishedAt}" />
                                    </span>
                                </div>
                            </div>
                            <div class="comment-text">
                                ${blog:paragraphs(comment.text)}
                            </div>
                            <%-- its author and admins; DeleteCommentAction checks it again --%>
                            <c:if test="${not empty account and (account.admin or account.login == comment.userLogin)}">
                                <form class="inline-form" action="<c:url value=''>
                                    <c:param name='action' value='deleteComment' />
                                    </c:url>" method="post">
                                    <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
                                    <input type="hidden" name="commentId" value="<c:out value='${comment.id}' />">
                                    <input type="hidden" name="postSlug" value="<c:out value='${post.slug}' />">
                                    <button type="submit" class="link-button"><fmt:message key="blog.delete" /></button>
                                </form>
                            </c:if>
                        </div>
                    </c:forEach>
                </c:otherwise>
            </c:choose>
        </div>
    </div>
</template:base>
<%-- A post with its related posts and its comments (PostDetailAction). Request attributes: post (its
     comments those the viewer may see: one waiting for approval only for its author and admins,
     marked), relatedPosts, reactions (its likes and whether the viewer likes and saved it); comment_failure, failure_message and commentText after a refused comment. The
     post's title is the page's <h1>. The head describes it as an article (fragment/meta.jspf): its
     excerpt, its one address, its dates, its category and its language (og:locale); its title and
     text carry lang when the post's language is not the page's (S9). --%>
<c:set var="postAddress" value="${blog:absoluteUrl(pageContext.request, blog:postPath(post.slug))}" />
<template:base htmlTitle="${post.title}" metaDescription="${blog:metaDescription(post.content)}"
               metaCanonical="${postAddress}" metaType="article" metaPublished="${post.published ? post.publishedAt : null}"
               metaModified="${post.updatedAt}" metaSection="${post.category.titleIn(pageLang)}" metaLocale="${post.language}">
    <%@ include file="/WEB-INF/fragment/notice.jspf" %>
    <article class="post card post-full">
        <div class="meta-info">
            <a href="<c:url value='${blog:authorPath(post.userLogin)}' />" class="user-login-link"><c:out value="${post.userLogin}" /></a>
            <span class="meta-info-time">
                <c:choose>
                    <c:when test="${post.published}"><format:date value="${post.publishedAt}" /></c:when>
                    <c:otherwise><format:date value="${post.createdAt}" /></c:otherwise>
                </c:choose>
            </span>
            <span class="post-reading-time"><fmt:message key="${blog:plural('blog.readingtime', post.readingMinutes, pageLang)}"><fmt:param value="${post.readingMinutes}" /></fmt:message></span>
            <c:if test="${not post.published}">
                <span class="post-draft"><fmt:message key="blog.draft" /></span>
            </c:if>
            <%-- published with a later date: listed only for its author and admins until then --%>
            <c:if test="${post.scheduled}">
                <span class="post-draft post-scheduled"><fmt:message key="blog.scheduled" /></span>
            </c:if>
            <c:if test="${post.pinned}">
                <span class="post-draft post-pinned"><fmt:message key="blog.pinned" /></span>
            </c:if>
        </div>
        <h1 class="post-title"${blog:langAttribute(post.language, pageLang)}><c:out value="${post.title}" /></h1>
        <%-- Markdown, rendered with raw HTML escaped and unsafe links refused (view.Markdown) --%>
        <div class="post-content-body post-markdown"${blog:langAttribute(post.language, pageLang)}>
            ${blog:markdown(post.content)}
        </div>
        <%-- Edit for the author; Delete for the author and admins. The actions check it again. Their
             accessible names say which post (review B13). --%>
        <c:if test="${not empty account and (account.login == post.userLogin or account.admin)}">
            <div class="post-manage">
                <c:if test="${account.login == post.userLogin}">
                    <fmt:message key="blog.a11y.editpost" var="editLabel"><fmt:param value="${post.title}" /></fmt:message>
                    <a href="<c:url value='/controller'><c:param name='action' value='editPost' /><c:param name='postSlug' value='${post.slug}' /></c:url>" class="post-manage-link" aria-label="<c:out value='${editLabel}' />"><fmt:message key="blog.edit" /></a>
                </c:if>
                <fmt:message key="blog.a11y.deletepost" var="deleteLabel"><fmt:param value="${post.title}" /></fmt:message>
                <a href="<c:url value='/controller'><c:param name='action' value='deletePost' /><c:param name='postSlug' value='${post.slug}' /></c:url>" class="post-manage-link" aria-label="<c:out value='${deleteLabel}' />"><fmt:message key="blog.delete" /></a>
                <%-- admins pin a post to the top of the feed, or unpin it (PinPostAction) --%>
                <c:if test="${account.admin}">
                    <c:set var="pinAction" value="${post.pinned ? 'unpinPost' : 'pinPost'}" />
                    <form class="inline-form" action="<c:url value='/controller'><c:param name='action' value='${pinAction}' /></c:url>" method="post">
                        <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
                        <input type="hidden" name="postId" value="<c:out value='${post.id}' />">
                        <c:choose>
                            <c:when test="${post.pinned}">
                                <fmt:message key="blog.a11y.unpinpost" var="pinLabel"><fmt:param value="${post.title}" /></fmt:message>
                                <button type="submit" class="link-button post-manage-link" aria-label="<c:out value='${pinLabel}' />"><fmt:message key="blog.unpin" /></button>
                            </c:when>
                            <c:otherwise>
                                <fmt:message key="blog.a11y.pinpost" var="pinLabel"><fmt:param value="${post.title}" /></fmt:message>
                                <button type="submit" class="link-button post-manage-link" aria-label="<c:out value='${pinLabel}' />"><fmt:message key="blog.pin" /></button>
                            </c:otherwise>
                        </c:choose>
                    </form>
                </c:if>
            </div>
        </c:if>
        <div class="post-content-footer">
            <div class="post-content-tags">
                <%@ include file="/WEB-INF/fragment/tag.jspf" %>
            </div>
            <div class="post-content-category">
                <span class="post-tags-label"><fmt:message key="blog.category" />:</span>${' '}
                <a href="<c:url value='${blog:categoryPath(post.category.slug)}' />" class="post-category-link"><format:category category="${post.category}" /></a>
            </div>
        </div>
        <%-- the likes (S14) of a post the public sees: their number for everyone, and for a member two
             toggle buttons (aria-pressed: whether they like it, whether they saved it), POSTs to
             likePost or unlikePost and savePost or unsavePost that come back here (the actions check
             the post again) --%>
        <c:if test="${post.published and not post.scheduled}">
            <div class="post-reactions" id="reactions">
                <span class="post-like-count"><fmt:message key="${blog:plural('blog.likecount', reactions.likes, pageLang)}"><fmt:param value="${reactions.likes}" /></fmt:message></span>
                <c:if test="${not empty account}">
                    <c:set var="likeAction" value="${reactions.liked ? 'unlikePost' : 'likePost'}" />
                    <form class="inline-form" action="<c:url value='/controller'><c:param name='action' value='${likeAction}' /></c:url>" method="post">
                        <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
                        <input type="hidden" name="postId" value="<c:out value='${post.id}' />">
                        <fmt:message key="blog.a11y.likepost" var="likeLabel"><fmt:param value="${post.title}" /></fmt:message>
                        <button type="submit" class="button button-small reaction-button" aria-pressed="${reactions.liked}" aria-label="<c:out value='${likeLabel}' />"><fmt:message key="blog.like" /></button>
                    </form>
                    <%-- saving it for later, to the member's private list "Saved" (SavePostAction) --%>
                    <c:set var="saveAction" value="${reactions.saved ? 'unsavePost' : 'savePost'}" />
                    <form class="inline-form" action="<c:url value='/controller'><c:param name='action' value='${saveAction}' /></c:url>" method="post">
                        <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
                        <input type="hidden" name="postId" value="<c:out value='${post.id}' />">
                        <fmt:message key="blog.a11y.savepost" var="saveLabel"><fmt:param value="${post.title}" /></fmt:message>
                        <button type="submit" class="button button-small reaction-button" aria-pressed="${reactions.saved}" aria-label="<c:out value='${saveLabel}' />"><fmt:message key="blog.savepost" /></button>
                    </form>
                </c:if>
            </div>
        </c:if>
    </article>
    <%-- plain links to share the post (view.ShareLinks: its address and title encoded, nothing loaded
         from those services) and its address as text to copy; only once the public may see it. The
         "Copy link" button is hidden in the markup: js/copy-link.js shows it where the clipboard can be
         written and says in the live region whether the copy worked; without the script the address
         stays to select. --%>
    <c:if test="${post.published and not post.scheduled}">
        <section class="share card" aria-labelledby="share-heading">
            <h2 id="share-heading" class="section-title"><fmt:message key="blog.share" /></h2>
            <ul class="share-list">
                <c:forEach items="${blog:shareLinks(postAddress, post.title)}" var="share">
                    <fmt:message key="${share.nameKey}" var="shareName" />
                    <fmt:message key="blog.a11y.share" var="shareLabel"><fmt:param value="${shareName}" /><fmt:param value="${post.title}" /></fmt:message>
                    <li><a href="<c:out value='${share.url}' />" class="share-link" rel="nofollow noopener noreferrer" aria-label="<c:out value='${shareLabel}' />"><c:out value="${shareName}" /></a></li>
                </c:forEach>
            </ul>
            <p class="permalink"><fmt:message key="blog.permalink" />${' '}<a href="<c:out value='${postAddress}' />" class="permalink-url"><c:out value="${postAddress}" /></a></p>
            <fmt:message key="blog.copylink.done" var="copiedText" />
            <fmt:message key="blog.copylink.failed" var="copyFailedText" />
            <div class="copy-link-row">
                <button type="button" class="button button-small copy-link" hidden data-url="<c:out value='${postAddress}' />" data-status="copy-status"
                        data-copied="<c:out value='${copiedText}' />" data-failed="<c:out value='${copyFailedText}' />"><fmt:message key="blog.copylink" /></button>
                <span id="copy-status" class="copy-status" role="status"></span>
            </div>
            <script src="<c:url value='/js/copy-link.js' />" defer></script>
        </section>
    </c:if>
    <%-- up to five visible posts in the same category or with a shared tag, newest first (relatedPosts,
         PostDetailAction); nothing when there are none --%>
    <c:if test="${not empty relatedPosts}">
        <section class="related-posts card" aria-labelledby="related-heading">
            <h2 id="related-heading" class="section-title"><fmt:message key="blog.relatedposts" /></h2>
            <ul class="related-list">
                <c:forEach items="${relatedPosts}" var="related">
                    <li>
                        <a href="<c:url value='${blog:postPath(related.slug)}' />" class="related-link"${blog:langAttribute(related.language, pageLang)}><c:out value="${related.title}" /></a>
                        <span class="related-meta"><c:out value="${related.userLogin}" />, <format:date value="${related.publishedAt}" /></span>
                    </li>
                </c:forEach>
            </ul>
        </section>
    </c:if>
    <section class="content-comment card" aria-labelledby="comments-heading">
        <h2 id="comments-heading" class="section-title"><fmt:message key="blog.comments" />: ${fn:length(post.comments)}</h2>
        <div class="write-comment">
            <c:choose>
                <c:when test="${empty account}">
                    <%-- back to this post after logging in (LoginAction keeps the target if it is safe) --%>
                    <c:url var="postTarget" value='${blog:postPath(post.slug)}' />
                    <p>
                        <a href="<c:url value='/controller'><c:param name='action' value='login' /><c:param name='target' value='${postTarget}' /></c:url>"><fmt:message key='blog.cantwritecomment' /></a>
                    </p>
                </c:when>
                <c:otherwise>
                    <form class="stacked-form" action="<c:url value='/controller'><c:param name='action' value='sendComment' /><c:param name='postSlug' value='${post.slug}' /></c:url>" method="post">
                        <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
                        <c:if test="${comment_failure}">
                            <p id="comment-error" class="form-failure-content" role="alert"><fmt:message key="${failure_message}" /></p>
                        </c:if>
                        <div class="form-field">
                            <label for="comment-content"><fmt:message key="blog.yourcomment" /> <span class="required-mark" aria-hidden="true">(<fmt:message key="blog.required" />)</span></label>
                            <textarea id="comment-content" name="comment-content" rows="6" placeholder="<fmt:message key='blog.commentplaceholder' />" required
                                      aria-describedby="${comment_failure ? 'comment-error ' : ''}comment-licence" ${comment_failure ? 'aria-invalid="true"' : ''}><c:out value="${commentText}" /></textarea>
                            <%-- what sending means for the comment's licence (CC BY 4.0, like the posts) --%>
                            <fmt:message key="blog.licence.url" var="licenceUrl" />
                            <p id="comment-licence" class="form-hint licence-note"><fmt:message key="blog.licence.comment" />${' '}<a href="<c:out value='${licenceUrl}' />" rel="license"><fmt:message key="blog.licence.name" /></a>.</p>
                        </div>
                        <button type="submit" class="button button-primary"><fmt:message key="blog.send" /></button>
                    </form>
                </c:otherwise>
            </c:choose>
        </div>
        <div class="content-comment-list">
            <c:choose>
                <c:when test="${fn:length(post.comments)==0}">
                    <p class="empty-state"><fmt:message key='blog.nocomment' /></p>
                </c:when>
                <c:otherwise>
                    <c:forEach items="${post.comments}" var="comment">
                        <%-- the id is the target of the links on the user's "Comments" tab --%>
                        <article class="comment" id="comment-<c:out value='${comment.id}' />">
                            <div class="meta-info">
                                <a href="<c:url value='${blog:authorPath(comment.userLogin)}' />" class="user-login-link"><c:out value="${comment.userLogin}" /></a>
                                <span class="meta-info-time"><format:date value="${comment.publishedAt}" /></span>
                                <%-- shown only to its author and admins until an admin approves it (decision 11) --%>
                                <c:if test="${not comment.approved}">
                                    <span class="post-draft comment-waiting"><fmt:message key="blog.comment.waiting" /></span>
                                </c:if>
                                <%-- changed by its author since (UpdateCommentAction) --%>
                                <c:if test="${not empty comment.updatedAt}">
                                    <span class="comment-edited"><fmt:message key="blog.edited" />${' '}<format:date value="${comment.updatedAt}" /></span>
                                </c:if>
                            </div>
                            <div class="comment-text">
                                ${blog:paragraphs(comment.text)}
                            </div>
                            <%-- the date in the accessible names of Edit and Delete: whose comment of when (review B13) --%>
                            <c:if test="${not empty account and (account.admin or account.id == comment.userId)}">
                                <fmt:formatDate value="${comment.publishedAt}" type="both" dateStyle="long" timeStyle="short" timeZone="UTC" var="commentDate" />
                            </c:if>
                            <%-- its author only, also when an admin (EditCommentAction checks it again) --%>
                            <c:if test="${not empty account and account.id == comment.userId}">
                                <fmt:message key="blog.a11y.editcomment" var="editCommentLabel"><fmt:param value="${comment.userLogin}" /><fmt:param value="${commentDate}" /></fmt:message>
                                <a href="<c:url value='/controller'><c:param name='action' value='editComment' /><c:param name='commentId' value='${comment.id}' /></c:url>" class="comment-manage-link" aria-label="<c:out value='${editCommentLabel}' />"><fmt:message key="blog.edit" /></a>
                            </c:if>
                            <%-- its author and admins; DeleteCommentAction checks it again --%>
                            <c:if test="${not empty account and (account.admin or account.id == comment.userId)}">
                                <form class="inline-form" action="<c:url value='/controller'><c:param name='action' value='deleteComment' /></c:url>" method="post">
                                    <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
                                    <input type="hidden" name="commentId" value="<c:out value='${comment.id}' />">
                                    <input type="hidden" name="postSlug" value="<c:out value='${post.slug}' />">
                                    <fmt:message key="blog.a11y.deletecomment" var="deleteCommentLabel"><fmt:param value="${comment.userLogin}" /><fmt:param value="${commentDate}" /></fmt:message>
                                    <button type="submit" class="link-button" aria-label="<c:out value='${deleteCommentLabel}' />"><fmt:message key="blog.delete" /></button>
                                </form>
                            </c:if>
                        </article>
                    </c:forEach>
                </c:otherwise>
            </c:choose>
        </div>
    </section>
</template:base>

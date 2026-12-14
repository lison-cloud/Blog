<%-- The logged-in member's settings (SettingsAction). Request attributes: user (the stored account);
     notice (after a successful change); profile_failure, account_failure or password_failure with
     failure_message after a refused one, when the typed values (param) are shown again; the message
     is announced and tied to its form's fields. Passwords are never shown again. --%>
<fmt:message key="blog.profsettings" var="settingsTitle" />
<template:base htmlTitle="${settingsTitle}">
    <div class="settings">
        <h1 class="page-title"><c:out value="${settingsTitle}" /></h1>
        <%@ include file="/WEB-INF/fragment/notice.jspf" %>

        <section class="card" aria-labelledby="profile-heading">
        <h2 id="profile-heading" class="section-title"><fmt:message key="blog.profile" /></h2>
        <c:if test="${profile_failure}">
            <p id="profile-error" class="form-failure-content" role="alert"><fmt:message key="${failure_message}" /></p>
        </c:if>
        <form class="stacked-form" action="<c:url value='/controller'><c:param name='action' value='updateProfile' /></c:url>" method="post">
            <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
            <div class="form-field">
                <label for="name"><fmt:message key="blog.name.first" /></label>
                <input type="text" id="name" name="name" maxlength="50" autocomplete="given-name" value="<c:out value='${profile_failure ? param.name : user.userInfo.name}' />"
                       ${profile_failure ? 'aria-invalid="true" aria-describedby="profile-error"' : ''}>
            </div>
            <div class="form-field">
                <label for="surname"><fmt:message key="blog.name.last" /></label>
                <input type="text" id="surname" name="surname" maxlength="50" autocomplete="family-name" value="<c:out value='${profile_failure ? param.surname : user.userInfo.surname}' />"
                       ${profile_failure ? 'aria-invalid="true" aria-describedby="profile-error"' : ''}>
            </div>
            <%-- shown on the member's page as plain text, paragraphs kept (blog:paragraphs) --%>
            <div class="form-field">
                <label for="bio"><fmt:message key="blog.bio" /></label>
                <textarea id="bio" name="bio" rows="5" maxlength="500" aria-describedby="bio-hint${profile_failure ? ' profile-error' : ''}"
                          ${profile_failure ? 'aria-invalid="true"' : ''}><c:out value="${profile_failure ? param.bio : user.userInfo.bio}" /></textarea>
                <p id="bio-hint" class="form-hint"><fmt:message key="blog.biohint" /></p>
            </div>
            <button type="submit" class="button button-primary"><fmt:message key="blog.save" /></button>
        </form>
        </section>

        <section class="card" aria-labelledby="account-heading">
        <h2 id="account-heading" class="section-title"><fmt:message key="blog.account" /></h2>
        <c:if test="${account_failure}">
            <p id="account-error" class="form-failure-content" role="alert"><fmt:message key="${failure_message}" /></p>
        </c:if>
        <form class="stacked-form" action="<c:url value='/controller'><c:param name='action' value='updateAccount' /></c:url>" method="post">
            <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
            <div class="form-field">
                <label for="email"><fmt:message key="blog.email" /> <span class="required-mark" aria-hidden="true">(<fmt:message key="blog.required" />)</span></label>
                <input type="email" id="email" name="email" maxlength="50" autocomplete="email" value="<c:out value='${account_failure ? param.email : user.email}' />" required
                       ${account_failure ? 'aria-invalid="true" aria-describedby="account-error"' : ''}>
            </div>
            <div class="form-field">
                <label for="login"><fmt:message key="blog.userLogin" /> <span class="required-mark" aria-hidden="true">(<fmt:message key="blog.required" />)</span></label>
                <input type="text" id="login" name="login" maxlength="50" autocomplete="username" value="<c:out value='${account_failure ? param.login : user.login}' />" required
                       ${account_failure ? 'aria-invalid="true" aria-describedby="account-error"' : ''}>
            </div>
            <div class="form-field">
                <label for="accountPassword"><fmt:message key="blog.currentpasswd" /> <span class="required-mark" aria-hidden="true">(<fmt:message key="blog.required" />)</span></label>
                <input type="password" id="accountPassword" name="password" autocomplete="current-password" required
                       ${account_failure ? 'aria-invalid="true" aria-describedby="account-error"' : ''}>
            </div>
            <button type="submit" class="button button-primary"><fmt:message key="blog.save" /></button>
        </form>
        </section>

        <section class="card" aria-labelledby="password-heading">
        <h2 id="password-heading" class="section-title"><fmt:message key="blog.changepasswd" /></h2>
        <c:if test="${password_failure}">
            <p id="password-error" class="form-failure-content" role="alert"><fmt:message key="${failure_message}" /></p>
        </c:if>
        <form class="stacked-form" action="<c:url value='/controller'><c:param name='action' value='changePassword' /></c:url>" method="post">
            <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
            <div class="form-field">
                <label for="currentPassword"><fmt:message key="blog.currentpasswd" /> <span class="required-mark" aria-hidden="true">(<fmt:message key="blog.required" />)</span></label>
                <input type="password" id="currentPassword" name="password" autocomplete="current-password" required
                       ${password_failure ? 'aria-invalid="true" aria-describedby="password-error"' : ''}>
            </div>
            <div class="form-field">
                <label for="newPassword"><fmt:message key="blog.newpasswd" /> <span class="required-mark" aria-hidden="true">(<fmt:message key="blog.required" />)</span></label>
                <input type="password" id="newPassword" name="newPassword" autocomplete="new-password" required
                       ${password_failure ? 'aria-invalid="true" aria-describedby="password-error"' : ''}>
            </div>
            <div class="form-field">
                <label for="passwordRepeat"><fmt:message key="blog.passwdrepeat" /> <span class="required-mark" aria-hidden="true">(<fmt:message key="blog.required" />)</span></label>
                <input type="password" id="passwordRepeat" name="passwordRepeat" autocomplete="new-password" required
                       ${password_failure ? 'aria-invalid="true" aria-describedby="password-error"' : ''}>
            </div>
            <button type="submit" class="button button-primary"><fmt:message key="blog.changepasswd" /></button>
        </form>
        </section>

        <%-- a member (role user) may ask to become a writer on its own page (S15) --%>
        <c:if test="${not account.writer}">
            <section class="card" aria-labelledby="writer-heading">
                <h2 id="writer-heading" class="section-title"><fmt:message key="blog.writerrequest.title" /></h2>
                <p><fmt:message key="blog.writerrequest.intro" />${' '}<a href="<c:url value='/controller'><c:param name='action' value='writerRequest' /></c:url>"><fmt:message key="blog.writerrequest.link" /></a></p>
            </section>
        </c:if>
    </div>
</template:base>

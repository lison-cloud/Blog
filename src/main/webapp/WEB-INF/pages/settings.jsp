<%-- The logged-in member's settings (SettingsAction). Request attributes: user (the stored account);
     notice (after a successful change); profile_failure, account_failure or password_failure with
     failure_message after a refused one, when the typed values (param) are shown again. Passwords are
     never shown again. --%>
<fmt:message key="blog.profsettings" var="settingsTitle" />
<template:base htmlTitle="${settingsTitle}">
    <div class="settings">
        <h2 class="post-title"><c:out value="${settingsTitle}" /></h2>
        <%@ include file="/WEB-INF/fragment/notice.jspf" %>

        <h3><fmt:message key="blog.profile" /></h3>
        <c:if test="${profile_failure}">
            <div class="form-failure-content"><fmt:message key="${failure_message}" /></div>
        </c:if>
        <form class="settings-form" action="<c:url value=''><c:param name='action' value='updateProfile' /></c:url>" method="post">
            <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
            <p>
                <label for="name"><fmt:message key="blog.name.first" /></label>
                <input type="text" id="name" name="name" maxlength="50" value="<c:out value='${profile_failure ? param.name : user.userInfo.name}' />">
            </p>
            <p>
                <label for="surname"><fmt:message key="blog.name.last" /></label>
                <input type="text" id="surname" name="surname" maxlength="50" value="<c:out value='${profile_failure ? param.surname : user.userInfo.surname}' />">
            </p>
            <input type="submit" value="<fmt:message key='blog.save' />">
        </form>

        <h3><fmt:message key="blog.account" /></h3>
        <c:if test="${account_failure}">
            <div class="form-failure-content"><fmt:message key="${failure_message}" /></div>
        </c:if>
        <form class="settings-form" action="<c:url value=''><c:param name='action' value='updateAccount' /></c:url>" method="post">
            <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
            <p>
                <label for="email"><fmt:message key="blog.email" /></label>
                <input type="email" id="email" name="email" maxlength="50" required value="<c:out value='${account_failure ? param.email : user.email}' />">
            </p>
            <p>
                <label for="login"><fmt:message key="blog.userLogin" /></label>
                <input type="text" id="login" name="login" maxlength="50" required value="<c:out value='${account_failure ? param.login : user.login}' />">
            </p>
            <p>
                <label for="accountPassword"><fmt:message key="blog.currentpasswd" /></label>
                <input type="password" id="accountPassword" name="password" required autocomplete="current-password">
            </p>
            <input type="submit" value="<fmt:message key='blog.save' />">
        </form>

        <h3><fmt:message key="blog.changepasswd" /></h3>
        <c:if test="${password_failure}">
            <div class="form-failure-content"><fmt:message key="${failure_message}" /></div>
        </c:if>
        <form class="settings-form" action="<c:url value=''><c:param name='action' value='changePassword' /></c:url>" method="post">
            <%@ include file="/WEB-INF/fragment/csrfField.jspf" %>
            <p>
                <label for="currentPassword"><fmt:message key="blog.currentpasswd" /></label>
                <input type="password" id="currentPassword" name="password" required autocomplete="current-password">
            </p>
            <p>
                <label for="newPassword"><fmt:message key="blog.newpasswd" /></label>
                <input type="password" id="newPassword" name="newPassword" required autocomplete="new-password">
            </p>
            <p>
                <label for="passwordRepeat"><fmt:message key="blog.passwdrepeat" /></label>
                <input type="password" id="passwordRepeat" name="passwordRepeat" required autocomplete="new-password">
            </p>
            <input type="submit" value="<fmt:message key='blog.changepasswd' />">
        </form>
    </div>
</template:base>

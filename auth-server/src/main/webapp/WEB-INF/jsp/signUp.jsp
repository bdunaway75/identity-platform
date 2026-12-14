<%@ page contentType="text/html;charset=UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%@ taglib prefix="form" uri="http://www.springframework.org/tags/form" %>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover" />
    <meta name="theme-color" content="#f9f8fc" />
    <meta name="apple-mobile-web-app-status-bar-style" content="default" />
    <title>Create account</title>
    <link rel="stylesheet" href="/auth-views.css" />
    <script src="/auth-forms.js" defer></script>
</head>
<body class="auth-page">
<c:set var="isPlatformFlow" value="${not empty platformRegisterDto}" />
<c:set var="modelName" value="${isPlatformFlow ? 'platformRegisterDto' : 'registerDto'}" />
<c:set var="signUpAction" value="${isPlatformFlow ? '/platform/signUp' : '/signUp'}" />
<c:set var="loginHref" value="${isPlatformFlow ? '/platform/login' : '/login'}" />
<c:set var="resolvedClientId" value="${not empty registerDto.clientId ? registerDto.clientId : param.client_id}" />
<c:if test="${not isPlatformFlow and not empty resolvedClientId}">
    <c:url var="loginHref" value="/login">
        <c:param name="client_id" value="${resolvedClientId}" />
    </c:url>
</c:if>
<div class="auth-shell">
    <form:form cssClass="auth-card" method="post" action="${signUpAction}" modelAttribute="${modelName}" autocomplete="on">
        <div class="auth-content">
            <div class="auth-header">
                <h1 class="auth-title">Set up your sign-in</h1>
                <div class="auth-subtitle">
                    Create your account so you can continue into the app after authorization.
                </div>
                <c:if test="${not isPlatformFlow and not empty resolvedClientId}">
                    <div class="auth-meta">
                        Client:
                        ${resolvedClientId}
                    </div>
                </c:if>
            </div>

            <c:if test="${not isPlatformFlow}">
                <form:hidden path="clientId" value="${resolvedClientId}" />
            </c:if>

            <form:errors path="*" element="div" cssClass="auth-error-list" />

            <div class="auth-field">
                <label class="auth-label" for="email">Email</label>
                <form:input
                        path="email"
                        id="email"
                        cssClass="auth-input"
                        type="email"
                        placeholder="you@example.com"
                        autocomplete="username"
                        required="true"
                />
            </div>

            <div class="auth-field">
                <label class="auth-label" for="password">Password</label>
                <form:password
                        path="password"
                        id="password"
                        cssClass="auth-input"
                        placeholder="At least 8 characters"
                        autocomplete="new-password"
                        minlength="8"
                        maxlength="72"
                        required="true"
                />
            </div>

            <div class="auth-field">
                <label class="auth-label" for="confirmPassword">Confirm password</label>
                <input
                        id="confirmPassword"
                        name="confirmPassword"
                        class="auth-input"
                        type="password"
                        placeholder="Re-enter your password"
                        autocomplete="new-password"
                        aria-describedby="passwordMatchMessage"
                        minlength="8"
                        maxlength="72"
                        required
                />
                <p id="passwordMatchMessage" class="auth-field-feedback" role="status" hidden></p>
            </div>

            <div class="auth-actions">
                <button class="auth-button" type="submit" data-submitting-label="Creating account...">Create account</button>
            </div>

            <div class="auth-divider"></div>

            <div class="auth-footer">
                Already have an account?<br/>
                <a href="${loginHref}">Back to sign in</a>
            </div>
        </div>
    </form:form>
</div>
<script>
    (() => {
        const password = document.getElementById("password");
        const confirmation = document.getElementById("confirmPassword");
        const feedback = document.getElementById("passwordMatchMessage");
        function validatePasswords() {
            const hasConfirmation = confirmation.value.length > 0;
            const matches = hasConfirmation && confirmation.value === password.value;
            const mismatch = hasConfirmation && !matches;
            confirmation.setCustomValidity(mismatch ? "Passwords do not match." : "");
            confirmation.setAttribute("aria-invalid", String(mismatch));
            [password, confirmation].forEach((input) => input.classList.toggle("auth-input-match", matches));
            confirmation.classList.toggle("auth-input-mismatch", mismatch);
            feedback.hidden = !hasConfirmation;
            feedback.dataset.match = String(matches);
            feedback.textContent = hasConfirmation ? (matches ? "Passwords match." : "Passwords do not match.") : "";
        }
        [password, confirmation].forEach((input) => {
            input.addEventListener("input", validatePasswords);
            input.addEventListener("change", validatePasswords);
        });
        password.form.addEventListener("submit", (event) => {
            validatePasswords();
            if (!password.form.reportValidity()) event.preventDefault();
        });
        validatePasswords();
    })();
</script>
</body>
</html>

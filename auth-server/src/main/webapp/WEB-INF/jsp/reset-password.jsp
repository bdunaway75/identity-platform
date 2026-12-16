<%@ page contentType="text/html;charset=UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%@ taglib prefix="spring" uri="http://www.springframework.org/tags" %>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover" />
    <meta name="theme-color" content="#f9f8fc" />
    <meta name="apple-mobile-web-app-status-bar-style" content="default" />
    <meta name="referrer" content="no-referrer" />
    <title>Choose a new password</title>
    <link rel="stylesheet" href="/auth-views.css" />
    <script src="/auth-forms.js" defer></script>
</head>
<body class="auth-page">
<main class="auth-shell">
    <form class="auth-card" method="post" action="/platform/reset-password">
        <input type="hidden" name="${_csrf.parameterName}" value="${_csrf.token}" />
        <div class="auth-content">
            <input type="hidden" name="code" value="<c:out value='${code}'/>" />
            <div class="auth-header">
                <h1 class="auth-title">Choose a new password</h1>
                <p class="auth-subtitle">Complete your reset within ${ttlMinutes} minutes of requesting the link.</p>
            </div>
            <spring:hasBindErrors name="credentials">
                <div class="auth-error-list" role="alert">
                    <c:forEach items="${errors.allErrors}" var="error">
                        <div><spring:message message="${error}" htmlEscape="true" /></div>
                    </c:forEach>
                </div>
            </spring:hasBindErrors>
            <div class="auth-field">
                <label class="auth-label" for="password">New password</label>
                <input type="password"
                        name="password"
                        id="password"
                        class="auth-input"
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
                <button class="auth-button" type="submit" data-submitting-label="Saving...">Reset password</button>
            </div>
            <div class="auth-footer"><a href="/platform/login">Back to sign in</a></div>
        </div>
    </form>
</main>
</body>
</html>

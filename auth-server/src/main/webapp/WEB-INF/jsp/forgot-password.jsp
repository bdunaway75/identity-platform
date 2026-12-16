<%@ page contentType="text/html;charset=UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover" />
    <meta name="theme-color" content="#f9f8fc" />
    <meta name="apple-mobile-web-app-status-bar-style" content="default" />
    <meta name="referrer" content="no-referrer" />
    <title>Forgot password</title>
    <link rel="stylesheet" href="/auth-views.css" />
    <script src="/auth-forms.js" defer></script>
</head>
<body class="auth-page">
<main class="auth-shell">
    <form class="auth-card" method="post" action="/platform/forgot-password">
        <input type="hidden" name="${_csrf.parameterName}" value="${_csrf.token}" />
        <div class="auth-content">
            <c:choose>
                <c:when test="${requested}">
                    <div class="auth-header">
                        <h1 class="auth-title">Check your email</h1>
                        <p class="auth-subtitle">If an account with this email address uses a password, we'll send you a reset link. The link expires in ${ttlMinutes} minutes.</p>
                    </div>
                </c:when>
                <c:otherwise>
                    <div class="auth-header">
                        <h1 class="auth-title">Forgot your password?</h1>
                        <p class="auth-subtitle">Enter your account email to get a password reset link.</p>
                    </div>
                    <c:if test="${invalidLink}">
                        <div class="auth-error-list" role="alert">This link is invalid or has expired. Request a new link below.</div>
                    </c:if>
                    <div class="auth-field">
                        <label class="auth-label" for="email">Email</label>
                        <input class="auth-input" type="email" id="email" name="email" autocomplete="email" required autofocus />
                    </div>
                    <div class="auth-actions">
                        <button class="auth-button" type="submit" data-submitting-label="Sending...">Send reset link</button>
                    </div>
                </c:otherwise>
            </c:choose>
            <div class="auth-footer"><a href="/platform/login">Back to sign in</a></div>
        </div>
    </form>
</main>
</body>
</html>

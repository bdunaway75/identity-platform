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
    <title>Sign in</title>
    <link rel="stylesheet" href="/auth-views.css" />
    <script src="/auth-forms.js" defer></script>
</head>
<body class="auth-page">
<c:set var="loginAction" value="${isPlatformFlow ? '/platform/login' : '/login'}" />
<c:set var="signUpHref" value="${isPlatformFlow ? '/platform/signUp' : '/signUp'}" />
<c:set var="resolvedClientId" value="${not empty registerDto.clientId ? registerDto.clientId : param.client_id}" />
<c:if test="${not isPlatformFlow and not empty resolvedClientId}">
    <c:url var="signUpHref" value="/signUp">
        <c:param name="client_id" value="${resolvedClientId}" />
    </c:url>
</c:if>
<c:set var="hasAuthMessage" value="${not empty param.message}" />
<div class="auth-shell">
    <form class="auth-card" method="post" action="${loginAction}" autocomplete="on">
        <c:if test="${not empty _csrf}">
            <input type="hidden" name="${_csrf.parameterName}" value="${_csrf.token}" />
        </c:if>
        <div class="auth-content">
            <div class="auth-header">
                <h1 class="auth-title">Welcome back</h1>
                <div class="auth-subtitle">
                    Sign in to continue to your workspace and finish the authorization flow securely.
                </div>
                <c:if test="${not isPlatformFlow and not empty resolvedClientId}">
                <div class="auth-meta">
                    Client:
                    <c:out value="${resolvedClientId}" />
                </div>
                </c:if>
            </div>

            <c:if test="${hasAuthMessage}">
            <div class="auth-notice" aria-live="polite">
                <c:out value="${param.message}" />
            </div>
            </c:if>

            <c:if test="${isPlatformFlow and not empty param.error}">
                <div class="auth-error-list" role="alert"><c:out value="${param.error}" /></div>
            </c:if>

            <c:if test="${isPlatformFlow and param.googleError eq 'true'}">
                <div class="auth-error-list" role="alert">Google sign-in failed. Please try again.</div>
            </c:if>

            <c:if test="${not isPlatformFlow}">
                <spring:hasBindErrors name="registerDto">
                    <div class="auth-error-list" role="alert">
                        <c:forEach items="${errors.allErrors}" var="error">
                            <div><spring:message message="${error}" htmlEscape="true" /></div>
                        </c:forEach>
                    </div>
                </spring:hasBindErrors>
                <input type="hidden" name="clientId" value="<c:out value='${resolvedClientId}' />" />
            </c:if>

            <div class="auth-field">
                <label class="auth-label" for="email">Email</label>
                <input
                        name="email"
                        value="<c:out value='${registerDto.email}' />"
                        id="email"
                        class="auth-input"
                        type="email"
                        autocomplete="username"
                        placeholder="you@example.com"
                        required="true"
                        autofocus="true"
                />
            </div>

            <div class="auth-field">
                <label class="auth-label" for="password">Password</label>
                <input
                        type="password"
                        name="password"
                        id="password"
                        class="auth-input"
                        autocomplete="current-password"
                        placeholder="At least 8 characters"
                        minlength="8"
                        maxlength="72"
                        required="true"
                />
            </div>

            <div class="auth-actions">
                <button class="auth-button" type="submit" data-submitting-label="Signing in...">Continue</button>
            </div>

            <c:if test="${isPlatformFlow}">
                <div class="auth-login-separator">or</div>
                <a class="auth-google-button" href="/oauth2/authorization/google">
                    <img src="/images/google-g.png" width="20" alt="" />
                    Sign in with Google
                </a>
            </c:if>

            <div class="auth-divider"></div>

            <div class="auth-footer">
                Need an account?<br/>
                <a href="${signUpHref}">Create one here</a>
            </div>
        </div>
    </form>
</div>
</body>
</html>

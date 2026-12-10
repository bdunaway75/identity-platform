import { useEffect } from "react";
import { userManager } from "../services/oidc";
import { clearSubscriptionTierCache } from "../../subscriptions/services/subscription";
import { clearPlatformApiCache } from "../../clients/services/platform";
import "../styles/Login.css";

function buildFallbackLogoutUrl() {
  const authority = String(userManager.settings.authority ?? "").trim();
  const clientId = String(userManager.settings.client_id ?? "").trim();
  const postLogoutRedirectUri = String(userManager.settings.post_logout_redirect_uri ?? "").trim();

  if (!authority) {
    return "/app/login";
  }

  const logoutUrl = new URL("/connect/logout", authority);

  if (clientId) {
    logoutUrl.searchParams.set("client_id", clientId);
  }

  if (postLogoutRedirectUri) {
    logoutUrl.searchParams.set("post_logout_redirect_uri", postLogoutRedirectUri);
  }

  return logoutUrl.toString();
}

function buildSignoutRequest(user) {
  const request = {};
  const clientId = String(userManager.settings.client_id ?? "").trim();
  const postLogoutRedirectUri = String(userManager.settings.post_logout_redirect_uri ?? "").trim();

  if (clientId) {
    request.client_id = clientId;
  }

  if (postLogoutRedirectUri) {
    request.post_logout_redirect_uri = postLogoutRedirectUri;
  }

  if (user?.id_token) {
    request.id_token_hint = user.id_token;
  }

  return request;
}

export default function Logout() {
  useEffect(() => {
    clearSubscriptionTierCache();
    clearPlatformApiCache();

    userManager
      .getUser()
      .then((user) => userManager.signoutRedirect(buildSignoutRequest(user)))
      .catch((error) => {
        console.error("Logout failed", error);
        window.location.replace(buildFallbackLogoutUrl());
      });
  }, []);

  return (
    <div className="login-root">
      <div className="login-shell">
        <div className="login-card">
          <div className="auth-brand"><img className="auth-brand-logo" src="/ip-favicon.png" alt="Identity Platform logo" /></div>
          <div className="logout-badge">Signing Out</div>
          <h1>Wrapping things up</h1>
          <p className="logout-copy">
            We are securely signing you out and returning you to the login screen.
          </p>
          <div className="logout-status" aria-live="polite">
            <span className="logout-spinner" aria-hidden="true" />
            <span>Ending your session...</span>
          </div>
          <div className="login-footer">You will be redirected automatically.</div>
        </div>
      </div>
    </div>
  );
}

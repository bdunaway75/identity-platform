import { useEffect } from "react";
import { userManager } from "../services/oidc";
import "../styles/Login.css";

export default function Callback() {
  useEffect(() => {
    userManager
      .signinCallback()
      .then((user) => {
        if (user) window.location.replace("/home");
      })
      .catch(err => {
        console.error("OIDC callback error", err);
        if (window.self === window.top) window.location.replace("/app/login");
      });
  }, []);

  return (
    <div className="login-root">
      <div className="login-shell">
        <div className="login-card">
          <div className="auth-brand"><img className="auth-brand-logo" src="/ip-favicon.png" alt="Identity Platform logo" /></div>
          <div className="callback-badge">Signing In</div>
          <h1>Welcome back</h1>
          <p className="callback-copy">
            We are finishing your secure sign-in and taking you to the dashboard now.
          </p>
          <div className="callback-status" aria-live="polite">
            <span className="callback-spinner" aria-hidden="true" />
            <span>Preparing your dashboard...</span>
          </div>
          <div className="login-footer">You will be redirected automatically.</div>
        </div>
      </div>
    </div>
  );
}

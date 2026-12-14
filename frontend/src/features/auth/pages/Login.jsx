import "../styles/Login.css";
import "../../../shared/styles/Errors.css";
import { useEffect, useState } from "react";
import { Link, useLocation } from "react-router-dom";

import LoginButton from "../../../shared/components/LoginButton";
import ErrorContainer from "../../../shared/components/ErrorContainer";

export default function Login() {
  const [errorMsg, setErrorMsg] = useState("");
  const location = useLocation();

  useEffect(() => {
    const searchParams = new URLSearchParams(location.search);
    if (searchParams.get("expired") === "1") {
      setErrorMsg("Your session expired. Please sign in again.");
    }
  }, [location.search]);

  return (
    <div className="login-root">
      <div className="login-shell">
        {errorMsg ? <ErrorContainer errors={errorMsg} /> : null}
        <div className="login-card">
          <div className="auth-brand">
            <img className="auth-brand-logo" src="/ip-favicon.png" alt="Identity Platform logo" />
          </div>
          <div className="login-kicker">Identity Platform</div>
          <h1>Welcome back.</h1>
          <p className="login-copy">
            Sign in with your platform account to access your workspace.
          </p>
          <LoginButton
            onError={() => setErrorMsg("Unable to authenticate.")}
          />
          <Link className="login-button login-button-secondary login-home-button" to="/">
            Return to home
          </Link>

          <div className="login-footer">
            Your workspace, one sign-in away
            <br />
            Need help? <a href="mailto:support@identificationplatform.com">support@identificationplatform.com</a>
          </div>
        </div>
      </div>
    </div>
  );
}

import { useEffect, useState } from "react";
import { Link, Navigate, useLocation, useNavigate } from "react-router-dom";
import StatusPage, { RedirectCountdown } from "../../../shared/components/StatusPage";

const REDIRECT_SECONDS = 5;

export default function ClientUpdateSuccess() {
  const location = useLocation();
  const navigate = useNavigate();
  const [secondsRemaining, setSecondsRemaining] = useState(REDIRECT_SECONDS);
  const successState = location.state ?? null;
  const kicker = String(successState?.kicker ?? "").trim() || "Success";
  const displayName = String(successState?.title ?? "").trim() || "Update complete";
  const displayIdentifier = String(successState?.identifier ?? "").trim();
  const detailLabel = String(successState?.detailLabel ?? "").trim();
  const detailValue = String(successState?.detailValue ?? "").trim();
  const message = String(successState?.message ?? "").trim() || "Your request completed successfully.";
  const redirectTo = String(successState?.redirectTo ?? "").trim() || "/home";
  const returnLabel = String(successState?.returnLabel ?? "").trim() || "Return now";

  useEffect(() => {
    if (secondsRemaining <= 0) {
      navigate(redirectTo, { replace: true });
      return undefined;
    }

    const timeoutId = window.setTimeout(() => {
      setSecondsRemaining((current) => Math.max(0, current - 1));
    }, 1000);

    return () => window.clearTimeout(timeoutId);
  }, [navigate, redirectTo, secondsRemaining]);

  if (!successState) {
    return <Navigate to="/home" replace />;
  }

  return (
    <StatusPage kicker={kicker} title={displayName} message={message}>
      {displayIdentifier ? <div className="status-id">{displayIdentifier}</div> : null}
      {detailValue ? <div className="status-detail">
        {detailLabel ? <div className="status-detail-label">{detailLabel}</div> : null}
        <div className="status-detail-value">{detailValue}</div>
      </div> : null}
      <RedirectCountdown seconds={secondsRemaining} duration={REDIRECT_SECONDS} label="Returning shortly" />
      <Link className="btn btn-primary" to={redirectTo}>{returnLabel}</Link>
    </StatusPage>
  );
}

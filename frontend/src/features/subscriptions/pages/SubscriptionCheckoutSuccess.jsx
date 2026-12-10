import { useEffect, useState } from "react";
import { useLocation } from "react-router-dom";
import { clearPlatformApiCache } from "../../clients/services/platform";
import { clearSubscriptionTierCache, clearPendingSubscriptionCheckout, getPendingSubscriptionCheckout } from "../services/subscription";
import StatusPage, { RedirectCountdown } from "../../../shared/components/StatusPage";

const REDIRECT_SECONDS = 5;

export default function SubscriptionCheckoutSuccess() {
  const location = useLocation();
  const [secondsRemaining, setSecondsRemaining] = useState(REDIRECT_SECONDS);
  const [pendingCheckout] = useState(() => getPendingSubscriptionCheckout());
  const expectedTierName = location.state?.tierName || pendingCheckout?.tierName || "";
  const customTitle = location.state?.title || "";
  const customMessage = location.state?.message || "";

  function clearSubscriptionState() {
    clearPendingSubscriptionCheckout();
    clearPlatformApiCache();
    clearSubscriptionTierCache();
  }

  function hardRefreshSubscriptions() {
    clearSubscriptionState();
    window.location.replace("/subscriptions");
  }

  useEffect(() => {
    clearSubscriptionState();
  }, []);

  useEffect(() => {
    if (secondsRemaining <= 0) {
      hardRefreshSubscriptions();
      return undefined;
    }

    const timeoutId = window.setTimeout(() => {
      setSecondsRemaining((current) => Math.max(0, current - 1));
    }, 1000);

    return () => window.clearTimeout(timeoutId);
  }, [secondsRemaining]);

  const title = customTitle || "Subscription active";
  const message = customMessage || "Your billing completed successfully and the subscription upgrade is confirmed.";

  return (
    <StatusPage kicker="Billing complete" title={title} message={message}>
      {expectedTierName ? <div className="status-id">{expectedTierName}</div> : null}
      <RedirectCountdown seconds={secondsRemaining} duration={REDIRECT_SECONDS} label="Returning to subscriptions shortly" />
      <button type="button" className="btn btn-primary" onClick={hardRefreshSubscriptions}>Back to subscriptions</button>
    </StatusPage>
  );
}

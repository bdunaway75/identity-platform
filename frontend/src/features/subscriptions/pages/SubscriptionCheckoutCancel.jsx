import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { clearPendingSubscriptionCheckout } from "../services/subscription";
import StatusPage, { RedirectCountdown } from "../../../shared/components/StatusPage";

const REDIRECT_SECONDS = 5;

export default function SubscriptionCheckoutCancel() {
  const [secondsRemaining, setSecondsRemaining] = useState(REDIRECT_SECONDS);

  useEffect(() => {
    clearPendingSubscriptionCheckout();
  }, []);

  useEffect(() => {
    if (secondsRemaining <= 0) {
      window.location.replace("/subscriptions");
      return undefined;
    }

    const timeoutId = window.setTimeout(() => {
      setSecondsRemaining((current) => Math.max(0, current - 1));
    }, 1000);

    return () => window.clearTimeout(timeoutId);
  }, [secondsRemaining]);

  return (
    <StatusPage kicker="Billing" title="Checkout canceled" tone="cancel" message="No subscription changes were made. You can return to the plans page whenever you are ready.">
      <RedirectCountdown seconds={secondsRemaining} duration={REDIRECT_SECONDS} label="Returning to subscriptions shortly" />
      <Link className="btn btn-primary" to="/subscriptions">Back to subscriptions</Link>
    </StatusPage>
  );
}

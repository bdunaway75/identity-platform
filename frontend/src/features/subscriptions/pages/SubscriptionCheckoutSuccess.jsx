import { useEffect, useMemo, useState } from "react";
import { useLocation } from "react-router-dom";
import { clearPlatformApiCache } from "../../clients/services/platform";
import { clearSubscriptionTierCache, clearPendingSubscriptionCheckout, getPendingSubscriptionCheckout } from "../services/subscription";
import "../styles/SubscriptionCheckoutStatus.css";

const REDIRECT_SECONDS = 5;

function buildCountdownDigits(seconds) {
  return Array.from({ length: seconds + 1 }, (_, index) => seconds - index);
}

export default function SubscriptionCheckoutSuccess() {
  const location = useLocation();
  const [secondsRemaining, setSecondsRemaining] = useState(REDIRECT_SECONDS);
  const [pendingCheckout] = useState(() => getPendingSubscriptionCheckout());
  const expectedTierName = location.state?.tierName || pendingCheckout?.tierName || "";
  const countdownDigits = useMemo(() => buildCountdownDigits(REDIRECT_SECONDS), []);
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
    <div className="subscription-checkout-page">
      <section className="subscription-checkout-card">
        <div className="subscription-checkout-kicker">Billing</div>
        <h1 className="subscription-checkout-title">{title}</h1>
        {expectedTierName ? (
          <div className="subscription-checkout-id">{expectedTierName}</div>
        ) : null}
        <p className="subscription-checkout-copy">{message}</p>
        <div className="subscription-checkout-redirect">
          <div className="subscription-checkout-countdown" aria-label={`${secondsRemaining} seconds remaining`}>
            <div className="subscription-checkout-countdown-window">
              <div
                className="subscription-checkout-countdown-strip"
                style={{ transform: `translateY(-${(REDIRECT_SECONDS - secondsRemaining) * 3.2}rem)` }}
              >
                {countdownDigits.map((digit) => (
                  <div className="subscription-checkout-countdown-digit" key={digit}>
                    {digit}
                  </div>
                ))}
              </div>
            </div>
            <div className="subscription-checkout-countdown-meta">
              <span className="subscription-checkout-countdown-label">seconds</span>
            </div>
          </div>
        </div>

        <div className="subscription-checkout-actions">
          <button
            type="button"
            className="subscription-checkout-link"
            onClick={hardRefreshSubscriptions}
          >
            Back to subscriptions
          </button>
        </div>
      </section>
    </div>
  );
}


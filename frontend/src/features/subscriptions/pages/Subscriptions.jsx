import { useSubscription } from "../context/SubscriptionContext";
import { createSubscriptionPortalSession } from "../services/subscription";
import { useState } from "react";
import { useSearchParams } from "react-router-dom";
import Button from "../../../shared/components/Button";
import StatusPage from "../../../shared/components/StatusPage";
import "../styles/Subscriptions.css";

function formatPrice(price) {
  const numericPrice = Number(price || 0);
  return new Intl.NumberFormat("en-US", { style: "currency", currency: "USD", maximumFractionDigits: 0 }).format(numericPrice);
}

function formatLimitValue(value) {
  const numericValue = Number(value || 0);
  return numericValue.toLocaleString();
}

function buildTierDescription(tier) {
  const description = String(tier?.description ?? "").trim();
  return description || `${tier?.name || "This tier"} supports ${formatLimitValue(tier?.allowedNumberOfRegisteredClients)} registered clients and ${formatLimitValue(tier?.allowedNumberOfGlobalUsers)} global users.`;
}

function buildTierHighlights(tier) {
  return [
    {
      label: "Registered clients",
      value: formatLimitValue(tier?.allowedNumberOfRegisteredClients),
    },
    {
      label: "Global users",
      value: formatLimitValue(tier?.allowedNumberOfGlobalUsers),
    },
    {
      label: "Global scopes",
      value: formatLimitValue(tier?.allowedNumberOfGlobalScopes),
    },
    {
      label: "Global authorities",
      value: formatLimitValue(tier?.allowedNumberOfGlobalAuthorities),
    },
  ];
}

function buildDowngradeConsequences(plan, usage) {
  const consequences = [];
  const totalClients = Number(usage?.registeredClients || 0);
  const totalUsers = Number(usage?.globalUsers || 0);
  const totalScopes = Number(usage?.globalScopes || 0);
  const totalAuthorities = Number(usage?.globalAuthorities || 0);

  if (totalClients > Number(plan?.allowedNumberOfRegisteredClients || 0)) {
    consequences.push(`registered clients (${totalClients}/${formatLimitValue(plan?.allowedNumberOfRegisteredClients)})`);
  }
  if (totalUsers > Number(plan?.allowedNumberOfGlobalUsers || 0)) {
    consequences.push(`users (${totalUsers}/${formatLimitValue(plan?.allowedNumberOfGlobalUsers)})`);
  }
  if (totalScopes > Number(plan?.allowedNumberOfGlobalScopes || 0)) {
    consequences.push(`scopes (${totalScopes}/${formatLimitValue(plan?.allowedNumberOfGlobalScopes)})`);
  }
  if (totalAuthorities > Number(plan?.allowedNumberOfGlobalAuthorities || 0)) {
    consequences.push(`authorities/roles (${totalAuthorities}/${formatLimitValue(plan?.allowedNumberOfGlobalAuthorities)})`);
  }

  return consequences;
}

export default function Subscriptions() {
  const { tierId, tierName, tiers, isDemoUser, limits, usage, status, error } = useSubscription();
  const [searchParams] = useSearchParams();
  const [checkoutError, setCheckoutError] = useState(() => searchParams.get("message") || "");
  const [pendingPlanId, setPendingPlanId] = useState("");
  const usageMetrics = [
    { label: "Registered clients", used: Number(usage.registeredClients || 0), limit: Number(limits.registeredClients || 0) },
    { label: "Client users", used: Number(usage.globalUsers || 0), limit: Number(limits.globalUsers || 0) },
    { label: "Scopes", used: Number(usage.globalScopes || 0), limit: Number(limits.globalScopes || 0) },
    { label: "Authorities", used: Number(usage.globalAuthorities || 0), limit: Number(limits.globalAuthorities || 0) },
  ];
  const sortedTiers = [...(Array.isArray(tiers) ? tiers : [])].sort((left, right) =>
    Number(left.price) - Number(right.price)
  );
  const currentTier = sortedTiers.find((tier) => tier.id === tierId) ?? null;
  const currentTierPrice = Number(currentTier?.price ?? 0);
  const isWorking = pendingPlanId.length > 0;

  if (status === "loading") {
    return <StatusPage kicker="Subscriptions" title="Loading your plans" message="Getting your current tier and available plans." tone="loading" />;
  }

  const handleSelectPlan = async (plan) => {
    if (!plan || isWorking || isDemoUser) {
      return;
    }
    const planId = String(plan?.id ?? plan?.name ?? "").trim();
    const isCurrentPlan = plan.id === tierId;
    const canChangePlan = String(plan?.stripePriceId ?? "").trim().length > 0;

    if (isCurrentPlan || !canChangePlan) {
      return;
    }

    setCheckoutError("");
    setPendingPlanId(planId);

    try {
      const portalUrl = await createSubscriptionPortalSession(plan);
      window.location.assign(portalUrl);
    } catch (error) {
      setCheckoutError(error?.message || "Unable to open subscription management.");
    } finally {
      setPendingPlanId("");
    }
  };

  return (
    <div className="subscriptions-page sunset-page">
      <header className="sunset-heading sunset-surface">
        <div className="subscriptions-kicker">Plans and billing</div>
        <h1>Subscriptions</h1>
        <p>Review your usage, compare plans, and manage your subscription.</p>
      </header>

      {(error || checkoutError) && <section className="subscriptions-alert-stack" aria-live="polite">
        {error && <div className="subscriptions-error" role="alert">{error}</div>}
        {checkoutError && <div className="subscriptions-error" role="alert">{checkoutError}</div>}
      </section>}

      <section className="subscriptions-panel subscriptions-current sunset-surface" aria-labelledby="current-plan-title">
        <div className="subscriptions-current-details">
          <div className="subscriptions-kicker">Current subscription</div>
          <h2 id="current-plan-title">{currentTier?.name || tierName}</h2>
          {currentTier && <div className="subscriptions-current-price">{formatPrice(currentTier.price)}<span>/ month</span></div>}
          <p>{isDemoUser ? "This demo uses an assigned plan. Subscription changes are disabled." : "Your current limits and usage across the platform."}</p>
        </div>
        <dl className="subscriptions-usage">
          {usageMetrics.map((metric) => (
            <div className="subscriptions-usage-item" key={metric.label} data-at-limit={metric.used > 0 && metric.used >= metric.limit}>
              <div className="subscriptions-usage-heading"><dt>{metric.label}</dt><dd><strong>{formatLimitValue(metric.used)}</strong><span> / {formatLimitValue(metric.limit)}</span></dd></div>
              <div className="subscriptions-usage-track" aria-hidden="true"><div style={{ width: Math.min(100, metric.used / Math.max(1, metric.limit) * 100) + "%" }} /></div>
            </div>
          ))}
        </dl>
      </section>

      <section className="subscriptions-panel sunset-surface" aria-labelledby="subscription-plans-title">
        <header className="subscriptions-section-heading">
          <div className="subscriptions-kicker">Find your fit</div>
          <h2 id="subscription-plans-title">Choose your plan</h2>
          <p>Compare what is included. Review and confirm any change securely with Stripe.</p>
        </header>
        {sortedTiers.length === 0 ? <p className="subscriptions-empty">No subscription plans are available right now.</p> : (
          <div className="subscriptions-tier-grid">
            {sortedTiers.map((plan) => {
              const planId = String(plan.id ?? plan.name).trim();
              const isCurrent = plan.id === tierId;
              const isPending = planId === pendingPlanId;
              const isLower = Number(plan.price) < currentTierPrice;
              const canSelect = !isCurrent && Boolean(plan.stripePriceId) && !isDemoUser;
              const consequences = isLower ? buildDowngradeConsequences(plan, usage) : [];
              const actionLabel = isLower ? "Downgrade to " + plan.name : "Upgrade to " + plan.name;
              return (
                <article className={"subscriptions-tier-card" + (isCurrent ? " is-current" : "")} key={plan.id} aria-busy={isPending}>
                  <div className="subscriptions-tier-name-row"><h3>{plan.name}</h3>{isCurrent && <span className="subscriptions-current-badge">Current plan</span>}</div>
                  <div className="subscriptions-tier-price">{formatPrice(plan.price)}<span>/ month</span></div>
                  <p className="subscriptions-tier-description">{buildTierDescription(plan)}</p>
                  <dl className="subscriptions-tier-limits">
                    {buildTierHighlights(plan).map((highlight) => <div key={highlight.label}><dt>{highlight.label}</dt><dd>{highlight.value}</dd></div>)}
                  </dl>
                  {consequences.length > 0 && <p className="subscriptions-tier-warning">Your current usage exceeds this plan's limits for {consequences.join(", ")}.</p>}
                  <Button variant={isCurrent || isLower ? "secondary" : "primary"} disabled={!canSelect || isWorking} onClick={() => handleSelectPlan(plan)}>
                    {isPending ? "Opening Stripe..." : isCurrent ? "Current plan" : isDemoUser ? "Unavailable in demo" : !plan.stripePriceId ? "Not available yet" : actionLabel}
                  </Button>
                </article>
              );
            })}
          </div>
        )}
      </section>
    </div>
  );
}

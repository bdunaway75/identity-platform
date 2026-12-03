import { useSubscription } from "../context/SubscriptionContext";
import { createSubscriptionPortalSession } from "../services/subscription";
import { useState } from "react";
import { useSearchParams } from "react-router-dom";
import "../../clients/styles/Clients.css";
import "../styles/Subscriptions.css";

function formatPrice(price) {
  const numericPrice = Number(price || 0);
  return numericPrice <= 0 ? "$0/mo" : `$${numericPrice}/mo`;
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
  const {
    tierId,
    tiers,
    isDemoUser,
    limits,
    usage,
    status,
    error,
  } = useSubscription();
  const [searchParams] = useSearchParams();
  const [checkoutError, setCheckoutError] = useState(() => searchParams.get("message") || "");
  const [pendingPlanId, setPendingPlanId] = useState("");
  const [pendingActionLabel, setPendingActionLabel] = useState("");
  const totalUsers = Number(usage?.globalUsers || 0);
  const totalClients = Number(usage?.registeredClients || 0);
  const totalScopes = Number(usage?.globalScopes || 0);
  const totalAuthorities = Number(usage?.globalAuthorities || 0);
  const allowedUsers = Number(limits?.globalUsers || 0);
  const allowedClients = Number(limits?.registeredClients || 0);
  const sortedTiers = [...(Array.isArray(tiers) ? tiers : [])].sort((left, right) =>
    Number(left.price) - Number(right.price)
  );
  const currentTier = sortedTiers.find((tier) => tier.id === tierId) ?? null;
  const visibleTiers = sortedTiers;
  const currentTierPrice = Number(currentTier?.price ?? 0);
  const isWorking = pendingPlanId.length > 0;

  if (status === "loading") {
    return (
      <div className="subscriptions-loading-state" aria-live="polite">
        <div className="subscriptions-loading-spinner" aria-hidden="true" />
        <div className="subscriptions-loading-copy">Loading plans...</div>
      </div>
    );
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
    setPendingActionLabel("Opening Stripe...");

    try {
      const portalUrl = await createSubscriptionPortalSession(plan);
      window.location.assign(portalUrl);
    } catch (error) {
      setCheckoutError(error?.message || "Unable to open subscription management.");
    } finally {
      setPendingPlanId("");
      setPendingActionLabel("");
    }
  };

  return (
    <div className="subscriptions-page">
      <div className="client-shell">
        <div className="client-header subscriptions-header">
          <div className="client-header-copy">
            <div className="client-title">Subscriptions</div>
            <div className="client-subtitle">
              {isDemoUser
                ? "Demo accounts stay on their assigned plan. Subscription changes are disabled."
                : "Compare plan limits and manage subscription access for your platform."}
            </div>
          </div>
        </div>

        {(error || checkoutError) ? (
          <section className="subscriptions-alert-stack" aria-live="polite">
            {error ? <div className="subscriptions-error">{error}</div> : null}
            {checkoutError ? <div className="subscriptions-error">{checkoutError}</div> : null}
          </section>
        ) : null}

        <section className="subscriptions-tier-grid">
          {visibleTiers.map((plan) => {
            const planId = String(plan?.id ?? plan?.name ?? "").trim();
            const isPendingPlan = planId.length > 0 && planId === pendingPlanId;
            const isCurrentPlan = plan.id === tierId;
            const isSelectedPlan = plan.id === tierId;
            const planPrice = Number(plan.price);
            const isHigherTier = planPrice > currentTierPrice;
            const isLowerTier = planPrice < currentTierPrice;
            const canCheckoutPlan = !isSelectedPlan && String(plan?.stripePriceId ?? "").trim().length > 0;
            const cardHoverable = !isSelectedPlan && !isDemoUser;
            const cardClickable = canCheckoutPlan && !isDemoUser;
            const cardActionLabel = isHigherTier ? "Upgrade plan" : isLowerTier ? "Downgrade plan" : "Select plan";
            const downgradeConsequences = isLowerTier ? buildDowngradeConsequences(plan, usage) : [];
            return (
              <article
                className={`subscriptions-tier-card${isCurrentPlan ? " is-current" : ""}${isLowerTier ? " is-downgrade-option" : ""}${cardHoverable ? " is-hoverable" : ""}${cardClickable ? " is-clickable" : ""}${isPendingPlan ? " is-busy" : ""}${isWorking && !isPendingPlan ? " is-blocked" : ""}`}
                key={plan?.id || plan?.name}
                onClick={() => handleSelectPlan(plan)}
                onKeyDown={(event) => {
                  if (event.key === "Enter" || event.key === " ") {
                    event.preventDefault();
                    handleSelectPlan(plan);
                  }
                }}
                role={cardClickable ? "button" : "article"}
                tabIndex={cardClickable ? 0 : -1}
                aria-disabled={cardClickable ? isWorking : undefined}
              >
                <div className="subscriptions-tier-top">
                  <div>
                    <div className="subscriptions-tier-name-row">
                      <h2 className="subscriptions-tier-name">{plan?.name}</h2>
                      {isCurrentPlan ? (
                        <>
                          <span className="subscriptions-tier-current-badge">Current plan</span>
                          {isDemoUser ? (
                            <span className="subscriptions-tier-locked-badge">Locked</span>
                          ) : null}
                        </>
                      ) : isPendingPlan ? (
                        <span className="subscriptions-tier-action-badge is-busy">
                          <span className="subscriptions-tier-action-spinner" aria-hidden="true" />
                          {pendingActionLabel || "Opening Stripe..."}
                        </span>
                      ) : isLowerTier ? (
                        <span className="subscriptions-tier-downgrade-badge">
                          {downgradeConsequences.length > 0 ? "Cleanup warning" : "Lower tier"}
                        </span>
                      ) : cardClickable ? (
                        <span className="subscriptions-tier-action-badge">
                          {cardActionLabel}
                        </span>
                      ) : null}
                    </div>
                    <div className="subscriptions-tier-price">{formatPrice(plan?.price)}</div>
                  </div>
                  <p className="subscriptions-tier-description">{buildTierDescription(plan)}</p>
                </div>

                <div className="subscriptions-tier-limits">
                  {buildTierHighlights(plan).map((highlight) => (
                    <div className="subscriptions-tier-limit-row" key={`${plan?.name}-${highlight.label}`}>
                      <span className="subscriptions-tier-limit-label">{highlight.label}</span>
                      <span className="subscriptions-tier-limit-value">{highlight.value}</span>
                    </div>
                  ))}
                </div>

                {isLowerTier ? (
                  <div className="subscriptions-tier-warning">
                    {downgradeConsequences.length > 0
                      ? `This downgrade would leave you over the new limit for ${downgradeConsequences.join(", ")}.`
                      : "This lower tier may require cleanup if your usage later exceeds its limits."}
                  </div>
                ) : null}

                {isCurrentPlan ? (
                  <div className="subscriptions-tier-usage">
                    <div className="subscriptions-tier-usage-row">
                      <span className="subscriptions-tier-usage-label">Clients in use</span>
                      <span className="subscriptions-tier-usage-value">{`${totalClients}/${allowedClients}`}</span>
                    </div>
                    <div className="subscriptions-tier-usage-row">
                      <span className="subscriptions-tier-usage-label">Users in use</span>
                      <span className="subscriptions-tier-usage-value">{`${totalUsers}/${allowedUsers}`}</span>
                    </div>
                    <div className="subscriptions-tier-usage-row">
                      <span className="subscriptions-tier-usage-label">Scopes in use</span>
                      <span className="subscriptions-tier-usage-value">{`${totalScopes}/${formatLimitValue(limits?.globalScopes)}`}</span>
                    </div>
                    <div className="subscriptions-tier-usage-row">
                      <span className="subscriptions-tier-usage-label">Authorities in use</span>
                      <span className="subscriptions-tier-usage-value">{`${totalAuthorities}/${formatLimitValue(limits?.globalAuthorities)}`}</span>
                    </div>
                  </div>
                ) : null}
              </article>
            );
          })}
        </section>
      </div>
    </div>
  );
}

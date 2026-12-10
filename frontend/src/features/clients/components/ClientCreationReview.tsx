import type { ReactNode } from "react";
import type { RegisteredClientApiPayload, RegisteredClientValidationErrors } from "../types/RegisteredClientForm";
import { authLabels, grantLabels } from "../constants/ClientSetupLabels";

type ClientCreationReviewProps = {
  payload: RegisteredClientApiPayload;
  baseUrl: string;
  errors: RegisteredClientValidationErrors;
  busy: boolean;
  onEdit: (section: number) => void;
};

function duration(minutes: number) {
  if (!Number.isFinite(minutes) || minutes <= 0) return "Not set";
  const unit = minutes % 1440 === 0 ? "day" : minutes % 60 === 0 ? "hour" : "minute";
  const value = unit === "day" ? minutes / 1440 : unit === "hour" ? minutes / 60 : minutes;
  return value + " " + unit + (value === 1 ? "" : "s");
}

function values(items: string[], pills = false): ReactNode {
  return items.length ? (
    <ul className={pills ? "client-creation-review-pills" : "client-creation-review-list"}>
      {items.map((item) => <li key={item}>{item}</li>)}
    </ul>
  ) : <span className="client-creation-review-empty">None added</span>;
}

function setting(enabled: boolean) {
  return <span className={"client-creation-review-state" + (enabled ? " is-enabled" : "")}>{enabled ? "Enabled" : "Disabled"}</span>;
}

export default function ClientCreationReview({ payload, baseUrl, errors, busy, onEdit }: ClientCreationReviewProps) {
  const sections = [
    {
      title: "Application details",
      fields: ["clientName", "clientOrigin"],
      rows: [
        ["Application name", payload.clientName || "Not set"],
        ["Application base URL", baseUrl || "Not set"],
      ],
    },
    {
      title: "Sign-in flow",
      fields: ["clientAuthenticationMethods", "authorizationGrantTypes", "redirectUris", "postLogoutRedirectUris"],
      rows: [
        ["Authentication", values(payload.clientAuthenticationMethods.map((value) => authLabels[value]))],
        ["Access flows", values(payload.authorizationGrantTypes.map((value) => grantLabels[value]))],
        ["Sign-in return URLs", values(payload.redirectUris)],
        ["Sign-out return URLs", values(payload.postLogoutRedirectUris)],
      ],
    },
    {
      title: "Permissions",
      fields: ["scopes", "roles", "authorities"],
      rows: [
        ["Scopes", values(payload.scopes, true)],
        ["Roles", values(payload.roles, true)],
        ["Authorities", values(payload.authorities, true)],
      ],
    },
    {
      title: "Security and sessions",
      fields: ["requireProofKey", "requireAuthorizationConsent", "accessTokenTimeToLive", "refreshTokenTimeToLive", "authorizationCodeTimeToLive", "reuseRefreshTokens"],
      rows: [
        ["Sign-in proof (PKCE)", setting(payload.clientSettings.requireProofKey)],
        ["User approval", setting(payload.clientSettings.requireAuthorizationConsent)],
        ["Access token lifetime", duration(payload.tokenSettings.accessTokenTimeToLive)],
        ["Refresh token lifetime", duration(payload.tokenSettings.refreshTokenTimeToLive)],
        ["Sign-in code lifetime", duration(payload.tokenSettings.authorizationCodeTimeToLive)],
        ["Refresh token reuse", setting(payload.tokenSettings.reuseRefreshTokens)],
      ],
    },
  ] as const;

  return (
    <div className="client-creation-review">
      {sections.map((section, index) => {
        const messages = [...new Set(section.fields.map((field) => errors[field]).filter(Boolean))];
        return (
          <section className="client-creation-review-section" key={section.title} aria-labelledby={"review-section-" + index}>
            <header>
              <h3 id={"review-section-" + index}>{section.title}</h3>
              <button type="button" onClick={() => onEdit(index)} disabled={busy} aria-label={"Edit " + section.title}>Edit</button>
            </header>
            <dl>
              {section.rows.map(([label, value]) => (
                <div className="client-creation-review-row" key={label}>
                  <dt>{label}</dt>
                  <dd>{value}</dd>
                </div>
              ))}
            </dl>
            {messages.map((message) => <p className="client-creation-error" role="alert" key={message}>{message}</p>)}
          </section>
        );
      })}
    </div>
  );
}

import "../styles/Docs.css";
import { useEffect } from "react";
import { Link, useLocation, useNavigate } from "react-router-dom";

const docSections = [
  {
    id: "overview",
    kicker: "Overview",
    title: "What Identity Platform does",
    paragraphs: [
      "Identity Platform is a hosted OAuth 2.0 and OpenID Connect auth server for teams that need to register apps, manage users, and work with tokens in one place.",
      "It keeps platform users separate from client users, so the people who manage apps are not mixed with the people who sign in to them.",
    ],
    highlights: [
      "Hosted OAuth 2.0 and OpenID Connect auth server",
      "Platform-user and client-user separation",
      "Client registry and user management",
      "Token viewing and invalidation tools",
    ],
  },
  {
    id: "protocols",
    kicker: "Protocols",
    title: "How apps connect",
    paragraphs: [
      "Apps connect with OAuth 2.0 and OpenID Connect. The server supports authorization code flow, PKCE for public clients, JWT access tokens, consent settings, and redirect URI validation.",
      "You can use normal OIDC client libraries instead of building a custom login flow around the service.",
    ],
    highlights: [
      "Authorization code flow and PKCE support",
      "JWT access-token issuance",
      "Registered redirect and logout URI validation",
      "Client-level token settings and grant-type control",
    ],
  },
  {
    id: "security",
    kicker: "Security",
    title: "Keys, tokens, and passwords",
    paragraphs: [
      "Passwords are stored as Argon2 hashes, issued tokens are handled through Spring Authorization Server and Spring Security, and protected platform APIs are guarded with JWT validation and backend authorization checks.",
      "JWT signing keys are rotated on a schedule. During rollover, older verification keys stay in the JWK set for a while so token checks keep working, and retired keys are removed later.",
      "Security checks stay on the backend, so ownership rules, role checks, and plan limits are not left to the frontend alone.",
    ],
    highlights: [
      "Argon2 password hashing",
      "Automatic RSA JWT signing-key rotation",
      "Published JWK set with inactive verification keys during rollover",
      "Backend JWT validation and authorization enforcement",
    ],
  },
  {
    id: "boundaries",
    kicker: "Boundaries",
    title: "Ownership rules and token controls",
    paragraphs: [
      "Platform users can only manage registered clients they own. Client-user management is scoped to those owned clients, and token inspection or invalidation flows are restricted to those same ownership boundaries.",
      "That means an admin can review issued tokens, invalidate a single token, invalidate all tokens for a client, and manage users without crossing client boundaries.",
      "It also keeps app admins separate from the end users who sign in to those apps.",
    ],
    highlights: [
      "Owned-client scoping for every admin action",
      "Single-token invalidation",
      "Per-client token invalidation",
      "User management tied to owned clients",
    ],
  },
  {
    id: "setup",
    kicker: "Setup",
    title: "What an app needs",
    paragraphs: [
      "To onboard an application, a customer creates a registered client, chooses the grant types and client authentication methods it needs, and defines the redirect URIs and post-logout redirect URIs the app will actually use.",
      "The backend validates redirect and logout URIs, checks client settings, supports PKCE rules for public flows, and keeps token lifetime settings on the client itself.",
      "Public browser-based applications typically use authorization code plus PKCE. Confidential applications can additionally use a client secret where appropriate.",
    ],
    highlights: [
      "Grant-type and client-authentication-method control",
      "Redirect and post-logout redirect validation",
      "PKCE-aware client configuration",
      "Client-level token TTL configuration",
    ],
  },
  {
    id: "integration",
    kicker: "Integration",
    title: "What apps get back",
    paragraphs: [
      "Applications should treat Identity Platform as their OpenID Provider and OAuth Authorization Server. Configure the authority URL, client id, redirect URI, post-logout redirect URI, and requested scopes in the app or SDK you are using.",
      "After that, the application redirects users into the hosted sign-in flow, receives the callback through the standard OIDC redirect path, and can validate or use the issued tokens with the expected issuer configuration.",
      "The backend also adds claims like the authorized party and normalized authorities so apps can make authorization decisions from the token they receive.",
    ],
    highlights: [
      "Normal OIDC authority/client configuration",
      "Hosted authorization flow and callback handling",
      "JWT claims include authorized party and authority data",
      "Designed to work with existing OIDC SDKs",
    ],
  },
  {
    id: "sessions",
    kicker: "Sessions",
    title: "Token and session behavior",
    paragraphs: [
      "Access token lifetime is controlled per registered client through token settings. The sign-in session on the server is separate, so token expiry and full sign-out are related but not the same thing.",
      "That lets apps use short-lived API tokens without forcing a full sign-in prompt every time a token expires, while still keeping logout, refresh, and session behavior explicit.",
      "In practice, token lifetimes, sign-in sessions, and revocation can be managed separately.",
    ],
    highlights: [
      "Per-client access-token and refresh-token settings",
      "Server-side sign-in session separated from token TTL",
      "Explicit logout and revocation behavior",
      "Separate token and session handling",
    ],
  },
  {
    id: "limits",
    kicker: "Limits",
    title: "Plan limits and backend checks",
    paragraphs: [
      "Limits around registered clients, users, scopes, and authorities are validated on the backend so entitlement rules cannot be bypassed by manipulating requests in the browser.",
      "The same plan data is shown in the app so customers can see what is available before saving changes, while the backend stays in charge of what is actually allowed.",
      "That keeps plan limits tied directly to the auth server instead of checking them only in the UI.",
    ],
    highlights: [
      "Backend validation of client, user, scope, and authority allowances",
      "Plan-aware feedback in the app",
      "Consistent subscription-to-limit mapping",
      "Usage rules enforced outside the browser",
    ],
  },
  {
    id: "onboarding",
    kicker: "Quick Start",
    title: "Basic onboarding flow for customer applications",
    steps: [
      "Create a registered client for the application you want to connect.",
      "Choose the grant types, authentication method, and redirect URIs the application requires.",
      "Enable PKCE for public clients and keep secrets only on confidential server-side clients.",
      "Configure your app or OIDC SDK with the authority URL, client id, callback URL, logout redirect URL, and scopes.",
      "Run the normal sign-in flow and validate the returned issuer, tokens, and callback behavior in your environment.",
    ],
  },
];

export default function Docs() {
  const { hash } = useLocation();
  const navigate = useNavigate();
  const activeIndex = Math.max(0, docSections.findIndex((section) => "#" + section.id === hash));
  const activeSection = docSections[activeIndex];
  const previousSection = docSections[activeIndex - 1];
  const nextSection = docSections[activeIndex + 1];

  useEffect(() => {
    const heading = document.getElementById("docs-title");
    heading.scrollIntoView({ block: "start", behavior: "instant" });
    heading.focus({ preventScroll: true });
  }, [activeSection.id]);

  return (
    <div className="docs-page sunset-page">
      <div className="docs-layout sunset-surface">
        <aside className="docs-outline" aria-label="Documentation contents">
          <div className="docs-outline-label">In this guide</div>
          <nav className="docs-outline-links">
            {docSections.map((section) => (
              <Link className="docs-outline-link" to={"#" + section.id} key={section.id}
                    aria-current={section.id === activeSection.id ? "page" : undefined}>
                {section.kicker}
              </Link>
            ))}
          </nav>
          <div className="docs-outline-help">
            Connecting your first app?
            <Link to="#onboarding">Follow the quick start</Link>
          </div>
        </aside>

        <article className="docs-content" aria-labelledby="docs-title">
          <header className="docs-header">
            <div className="docs-kicker">Documentation</div>
            <h1 id="docs-title" tabIndex={-1}>How Identity Platform works</h1>
            <p className="docs-intro">
              Learn how to connect your applications, configure clients, and manage users and access.
            </p>
            <Link className="docs-start-link" to="#onboarding">
              Start with your first application <span aria-hidden="true">&rarr;</span>
            </Link>
            <div className="docs-mobile-navigation">
              <label htmlFor="docs-section">Choose a topic</label>
              <select id="docs-section" value={activeSection.id} onChange={(event) => navigate("#" + event.target.value)}>
                {docSections.map((section) => (
                  <option value={section.id} key={section.id}>{section.kicker}</option>
                ))}
              </select>
            </div>
          </header>

          <section className="docs-article-section" id={activeSection.id}
                   aria-labelledby={activeSection.id + "-heading"}>
            <div className="docs-kicker">{activeSection.kicker}</div>
            <h2 id={activeSection.id + "-heading"}>{activeSection.title}</h2>
            {activeSection.paragraphs?.map((paragraph) => (
              <p key={paragraph}>{paragraph}</p>
            ))}
            {activeSection.highlights && (
              <ul className="docs-highlight-list">
                {activeSection.highlights.map((highlight) => <li key={highlight}>{highlight}</li>)}
              </ul>
            )}
            {activeSection.steps && (
              <ol className="docs-step-list">
                {activeSection.steps.map((step) => <li key={step}>{step}</li>)}
              </ol>
            )}
          </section>

          <footer className="docs-footer" aria-label="Documentation pagination">
            {previousSection && (
              <Link className="docs-page-previous" to={"#" + previousSection.id}>
                <span className="docs-pagination-label">Previous</span>
                {previousSection.kicker}
              </Link>
            )}
            {nextSection && (
              <Link className="docs-page-next" to={"#" + nextSection.id}>
                <span className="docs-pagination-label">Next</span>
                {nextSection.kicker}
              </Link>
            )}
          </footer>
        </article>
      </div>
    </div>
  );
}

import { useEffect, useRef, useState } from "react";
import type { FormEvent } from "react";
import { Popover, TagsInput } from "@mantine/core";
import { ClientAuthenticationMethods } from "../constants/ClientAuthenticationMethods";
import { AuthorizationGrants } from "../constants/AuthorizationGrantTypes";
import type { RegisteredClientBaseFields, RegisteredClientFieldName, RegisteredClientApiPayload, RegisteredClientValidationErrors } from "../types/RegisteredClientForm";
import TextInput from "../../../shared/components/TextInput";
import type { RegisteredClientClientSettings, RegisteredClientTokenSettings, RegisteredClientDto } from "../types/RegisteredClientDto";
import { ClientValidationMessages } from "../constants/ClientValidationMessages";
import { Link } from "react-router-dom";
import Button from "../../../shared/components/Button";
import ClientCreationReview from "./ClientCreationReview";
import { authLabels, grantLabels } from "../constants/ClientSetupLabels";
import { useSubscription } from "../../subscriptions/context/SubscriptionContext";
import "../styles/ClientCreationFlow.css";

const steps = [
  {
    title: "Application details",
    heading: "Start with your application",
    description: "Give your application a recognizable name and tell us where it runs. These details help you identify it in your registry.",
    includes: ["Application name", "Application base URL"],
    icon: "M3 4h18v16H3zM3 9h18M7 6.5h.01M10 6.5h.01M8 13h8M8 16h5",
  },
  {
    title: "Sign-in flow",
    heading: "Choose how people sign in",
    description: "Set up how your application connects to Identity Platform and where people return after signing in or out.",
    includes: ["Authentication methods", "Grant types", "Sign-in return URLs", "Sign-out return URLs"],
    icon: "M14 4h6v16h-6M3 12h12M10 7l5 5-5 5",
  },
  {
    title: "Permissions",
    heading: "What should users be allowed to do in your application?",
    description: "Define what your application can request from Identity Platform, then add the roles and permissions you can assign to its users.",
    includes: ["Scopes", "Roles", "Authorities"],
    icon: "m12 3 8 3v6c0 4-4 7-8 9-4-2-8-5-8-9V6l8-3Zm-4 9 3 3 5-6",
  },
  {
    title: "Security and sessions",
    heading: "How should Identity Platform protect sign-in and manage tokens?",
    description: "Choose whether users approve access, how sign-in codes are protected, and how long your application's tokens remain valid.",
    includes: ["Sign-in protections", "Authorization consent", "Token lifetimes", "Refresh-token behavior"],
    icon: "M6 11h12v10H6zM8 11V7a4 4 0 0 1 8 0v4M12 15v3",
  },
  {
    title: "Review and create",
    heading: "Make sure everything looks right",
    description: "Review your choices together before creating the client. You will be able to return to any section to make changes.",
    includes: ["Application summary", "Sign-in configuration", "Access and security"],
    icon: "M7 3h10v3h4v15H3V6h4V3Zm0 3h10M7 11l2 2 3-3M7 17h10",
  },
];

const signInScreens = [
  {
    heading: "How does your application prove it's allowed to connect to Identity Platform?",
    summary: "Choose an authentication method based on where your application runs.",
    description: (<>Your application needs to identify itself to Identity Platform when requesting access. The right method <strong>depends on where it runs</strong>. One way to do this is with a <strong>client secret</strong>, a <strong>password Identity Platform gives your application to prove its identity</strong>. Browser and mobile apps cannot keep this password hidden from the people using them, so they use <strong>None</strong>. An application with a <strong>private backend</strong> can keep it on its server and use a secret-based method, or use another authentication method such as a private key or certificate.</>),
  },
  {
    heading: "How will your application use Identity Platform: to sign users in, renew their access, or connect a backend service?",
    summary: "Choose user sign-in, renewed user access, or service access without a user. You can select more than one.",
    description: (<>When someone uses your frontend, it sends them to <strong>Identity Platform to sign in</strong>. After sign-in, your application receives tokens so it can make requests on that user's behalf. This is <strong>Authorization Code</strong>. A <strong>backend service</strong> could be a scheduled job that calls an API without anyone opening your application or signing in. It uses its own application credentials to request a token from Identity Platform. This is <strong>Client Credentials</strong>. <strong>Refresh Token</strong> lets your application renew a user's access when an access token expires, without asking them to sign in again. Choose the options your application needs; you can select more than one.</>),
  },
  {
    heading: "Where should people return after signing in?",
    description: "This is your application's sign-in callback: the page that finishes the login process. Add an exact address, or a path such as /callback to use the application base URL you entered earlier.",
  },
  {
    heading: "Where should people go after signing out?",
    description: "Choose where someone lands after signing out, such as your application's home page. This is optional. Add a full address or a path such as /signed-out.",
  },
];

const signInFields = ["clientAuthenticationMethods", "authorizationGrantTypes", "redirectUris", "postLogoutRedirectUris"] as const;
type SignInField = typeof signInFields[number];

const authDescriptions: Record<string, string> = {
  none: "For browser and mobile apps. No client secret is stored in the application.",
  client_secret_basic: "For a trusted backend. Sends the client ID and secret in the request's authorization header.",
  client_secret_post: "For a trusted backend. Sends the client ID and secret in the token request body.",
  client_secret_jwt: "Signs a short-lived authentication assertion using a shared secret. Requires JWT setup in your application.",
  private_key_jwt: "Signs an authentication assertion with your application's private key. Requires key configuration.",
  tls_client_auth: "Uses a client certificate to identify the application. Requires mutual TLS configuration.",
  self_signed_tls_client_auth: "Uses a registered self-signed client certificate. Requires mutual TLS configuration.",
};
const grantDescriptions: Record<string, string> = {
  authorization_code: "Authorization Code: your frontend sends users to Identity Platform to sign in, then receives tokens to make requests on their behalf.",
  refresh_token: "Refresh Token: renew a user's access when their access token expires, without another sign-in.",
  client_credentials: "Client Credentials: a service, such as a scheduled job, uses its own credentials to get access from Identity Platform without a user signing in.",
};

const permissionFields = ["scopes", "roles", "authorities"] as const;
type PermissionField = typeof permissionFields[number];

const permissionScreens = [
  {
    heading: "What access can your application ask Identity Platform for?",
    summary: "Add the scopes your application is allowed to request. For OpenID Connect sign-in, include openid.",
    description: (<>A <strong>scope</strong> names a type of access your application can request from Identity Platform. For example, <strong>openid</strong> is used for OpenID Connect sign-in, <strong>profile</strong> requests basic profile information, and <strong>email</strong> requests email information. You can also define scopes such as <strong>reports:read</strong> for your own API. Adding a scope here allows the application to request it; it does not automatically grant every user that access. Your application or API must check the access it receives.</>),
    label: "Allowed scopes",
    placeholder: "e.g. openid or reports:read",
    examples: ["openid", "profile", "email", "reports:read"],
  },
  {
    heading: "What kinds of users will your application have?",
    summary: "Define role names you can assign to users later, such as ADMIN or SUPPORT. This is optional.",
    description: (<>A <strong>role</strong> describes a user's responsibility in your application, such as <strong>ADMIN</strong>, <strong>SUPPORT</strong>, or <strong>MEMBER</strong>. This section creates the list of roles available for this client. You assign them to individual users later. Identity Platform stores role names in uppercase with a <strong>ROLE_</strong> prefix, so ADMIN becomes ROLE_ADMIN. A role name does not automatically enable features: your application or API decides what someone with that role can do. Roles and authorities share your plan's allowance.</>),
    label: "Available roles (optional)",
    placeholder: "e.g. ADMIN or SUPPORT",
    examples: ["ADMIN", "SUPPORT", "MEMBER"],
  },
  {
    heading: "Which actions will users need permission to perform?",
    summary: "Define individual permission names, such as READ_REPORTS or MANAGE_USERS. This is optional.",
    description: (<>An <strong>authority</strong> names a specific permission your application understands, such as <strong>READ_REPORTS</strong> or <strong>MANAGE_USERS</strong>. A role describes a type of user; an authority describes an action they may perform. Add the permission names your application will check, then assign them to users later. Creating a name here does not enforce it automatically, and assigning a role does not automatically assign these authorities. Your application or API must check the user's assigned permissions before allowing an action. Roles and authorities share your plan's allowance.</>),
    label: "Available authorities (optional)",
    placeholder: "e.g. READ_REPORTS or MANAGE_USERS",
    examples: ["READ_REPORTS", "MANAGE_USERS"],
  },
];

const securityScreens = [
  {
    field: "requireProofKey", section: "clientSettings", kind: "toggle",
    heading: "Should your application prove it started the sign-in?",
    summary: "PKCE helps stop someone else from using a sign-in code meant for your application.",
    description: (<>When someone signs in through Identity Platform, your application receives a <strong>temporary authorization code</strong>. With <strong>PKCE</strong>, your application creates a one-time proof before sign-in and provides it when exchanging that code for tokens. This helps prevent someone who intercepts the code from using it. PKCE is <strong>required for browser and mobile apps using Authorization Code</strong>. It is separate from a client secret and must be supported by your application's sign-in library. Identity Platform requires PKCE to be off when Client Credentials is enabled or Authorization Code is not enabled.</>),
    label: "Require proof key for sign-in (PKCE)",
  },
  {
    field: "requireAuthorizationConsent", section: "clientSettings", kind: "toggle",
    heading: "Should users approve the access your application requests?",
    summary: "Ask users to approve requested access before Identity Platform gives it to your application.",
    description: (<>A <strong>consent screen</strong> tells someone what access your application is requesting, such as profile or email information, and asks them to approve it. This is separate from entering their password to sign in. Turn it on when you want Identity Platform to <strong>ask for approval before granting access</strong>; previously approved access may not need another prompt. Turning it off allows sign-in to continue without requiring this approval screen. It applies to flows where a user signs in, not a service using Client Credentials.</>),
    label: "Require user approval",
  },
  {
    field: "accessTokenTimeToLive", section: "tokenSettings", kind: "number",
    heading: "How long should an access token work?",
    summary: "An access token lets your application make authorized requests. Choose its lifetime in minutes.",
    description: (<>An <strong>access token</strong> is what your application presents when calling a protected API. After its lifetime ends, that token no longer works. With Refresh Token enabled, the application can request another access token without a browser sign-in. Otherwise it must start the sign-in flow again; an existing Identity Platform login session may let the user return without typing their password. This setting controls <strong>token validity</strong>, not the browser tab or Identity Platform's login-session lifetime. Shorter lifetimes reduce how long a stolen token could be used. Enter a <strong>positive whole number of minutes</strong>.</>),
    label: "Access token lifetime (minutes)",
  },
  {
    field: "refreshTokenTimeToLive", section: "tokenSettings", kind: "number",
    heading: "How long can access be renewed without another sign-in?",
    summary: "A refresh token lets your application request new access tokens. Choose its lifetime in minutes.",
    description: (<>A <strong>refresh token</strong> is used to request new access tokens after the current access token expires. Once the refresh token expires, your application must obtain new tokens through sign-in instead. For example, <strong>1,440 minutes is one day</strong> and <strong>43,200 minutes is 30 days</strong>. This does not set the lifetime of Identity Platform's login cookie. It applies when the <strong>Refresh Token</strong> grant is enabled.</>),
    label: "Refresh token lifetime (minutes)",
  },
  {
    field: "authorizationCodeTimeToLive", section: "tokenSettings", kind: "number",
    heading: "How quickly must your application finish sign-in?",
    summary: "Set how long the temporary sign-in code can be exchanged for tokens, in minutes.",
    description: (<>After a user signs in, Identity Platform returns a short-lived <strong>authorization code</strong> to your application's callback URL. Your application exchanges it for tokens to finish the sign-in process. This setting is the <strong>time limit for that exchange</strong>. The code can only be used once; it is not an access token or a refresh token, and its expiry does not log out an already signed-in user. It applies to the <strong>Authorization Code</strong> grant.</>),
    label: "Sign-in code lifetime (minutes)",
  },
  {
    field: "reuseRefreshTokens", section: "tokenSettings", kind: "toggle",
    heading: "Should the refresh token change when access is renewed?",
    summary: "Turn reuse off to issue a replacement refresh token each time access is renewed.",
    description: (<>With <strong>reuse enabled</strong>, your application keeps using the same refresh token until it expires or is invalidated. With <strong>reuse disabled</strong>, renewing access also returns a new refresh token and replaces the old one. This is called <strong>refresh-token rotation</strong>. Your application must save and use the newest refresh token for its next renewal. This setting applies when the <strong>Refresh Token</strong> grant is enabled.</>),
    label: "Reuse the same refresh token",
  },
] as const;
type SecurityField = typeof securityScreens[number]["field"];

type ClientCreationFlowProps = {
  isEditMode: boolean;
  client: RegisteredClientDto;
  reviewPayload: RegisteredClientApiPayload;
  reviewBaseUrl: string;
  validationErrors: RegisteredClientValidationErrors;
  isSubmitting: boolean;
  submitError: string;
  onSubmit: () => void;
  onChange: <K extends RegisteredClientFieldName>(field: K, value: RegisteredClientBaseFields[K]) => void;
  validateSignIn: (field: SignInField, values?: string[]) => string;
  validateBaseUrl: (value: string) => string;
  onClientSetting: (field: keyof RegisteredClientClientSettings, value: boolean) => void;
  onTokenSetting: <K extends keyof RegisteredClientTokenSettings>(field: K, value: RegisteredClientTokenSettings[K]) => void;
  validateSecurity: (field: SecurityField) => string;
  permissionLimits: Record<PermissionField, number>;
  normalizePermissionValues: (field: PermissionField, values: string[]) => string[];
  validatePermissions: (field: PermissionField, values: string[]) => string;
};

export default function ClientCreationFlow({ isEditMode, client, onChange, validateBaseUrl, validateSignIn, permissionLimits, normalizePermissionValues, validatePermissions, onClientSetting, onTokenSetting, validateSecurity, reviewPayload, reviewBaseUrl, validationErrors, isSubmitting, submitError, onSubmit }: ClientCreationFlowProps) {
  const flowSteps = steps.map((step, index) => isEditMode && index === 4
    ? { ...step, title: "Review and save", heading: "Review your client's settings", description: "Edit any section, then save your changes when everything looks right." }
    : step);
  const [activeStep, setActiveStep] = useState(isEditMode ? 4 : 0);
  const [reviewEditing, setReviewEditing] = useState(false);
  const [showOverview, setShowOverview] = useState(true);
  const [applicationStage, setApplicationStage] = useState(1);
  const [signInStage, setSignInStage] = useState(0);
  const [permissionStage, setPermissionStage] = useState(0);
  const [securityStage, setSecurityStage] = useState(0);
  const [permissionDrafts, setPermissionDrafts] = useState({ scopes: "", roles: "", authorities: "" });
  const [uriDraft, setUriDraft] = useState("");
  const [fieldError, setFieldError] = useState("");
  const [direction, setDirection] = useState("forward");
  const headingRef = useRef<HTMLHeadingElement>(null);
  const initialRender = useRef(true);
  const { limits, usage, status } = useSubscription();
  const hasCapacity = isEditMode || Number(limits.registeredClients || 0) > Number(usage.registeredClients || 0);
  const step = flowSteps[activeStep];
  const lastStep = activeStep === flowSteps.length - 1;
  const reviewErrors: RegisteredClientValidationErrors = { ...validationErrors };
  for (const field of permissionFields) {
    const error = permissionError(field, client[field]);
    if (error) reviewErrors[field] = error;
  }
  const hasReviewErrors = Object.values(reviewErrors).some(Boolean);

  useEffect(() => {
    if (initialRender.current) {
      initialRender.current = false;
      return;
    }
    headingRef.current?.focus({ preventScroll: true });
  }, [activeStep, showOverview, applicationStage, signInStage, permissionStage, securityStage]);

  function showApplicationError(): boolean {
    const nameError = client.clientName.trim() ? "" : ClientValidationMessages.clientNameRequired;
    const urlError = validateBaseUrl(client.clientOrigin);
    if (!nameError && !urlError) return false;
    setShowOverview(false);
    setActiveStep(0);
    setApplicationStage(nameError ? 1 : 2);
    setFieldError(nameError || urlError);
    return true;
  }

  function showSignInError(): boolean {
    for (let index = 0; index < signInFields.length; index++) {
      const error = validateSignIn(signInFields[index]);
      if (error) {
        setShowOverview(false);
        setActiveStep(1);
        setSignInStage(index);
        setFieldError(error);
        return true;
      }
    }
    return false;
  }

  function permissionError(field: PermissionField, values: string[]): string {
    if (values.length > permissionLimits[field]) {
      return field === "scopes"
        ? "Your plan has no room for another scope. Remove a scope or update your plan."
        : "Roles and authorities share your plan's allowance. Remove an entry or update your plan.";
    }
    return validatePermissions(field, values);
  }

  function changePermissions(field: PermissionField, values: string[]) {
    const normalized = [...new Set(normalizePermissionValues(field, values))];
    const error = permissionError(field, normalized);
    if (normalized.length > permissionLimits[field]) {
      setFieldError(error);
      return;
    }
    onChange(field, normalized);
    setFieldError("");
  }

  function showPermissionError(): boolean {
    for (let index = 0; index < permissionFields.length; index++) {
      const field = permissionFields[index];
      const error = permissionError(field, client[field]);
      if (error) {
        setShowOverview(false);
        setActiveStep(2);
        setPermissionStage(index);
        setFieldError(error);
        return true;
      }
    }
    return false;
  }

  function showSecurityError(): boolean {
    for (let index = 0; index < securityScreens.length; index++) {
      const error = validateSecurity(securityScreens[index].field);
      if (error) {
        setShowOverview(false);
        setActiveStep(3);
        setSecurityStage(index);
        setFieldError(error);
        return true;
      }
    }
    return false;
  }

  function goToStep(index: number) {
    if (index > 0 && showApplicationError()) return;
    if (index > 1 && showSignInError()) return;
    if (index > 2 && showPermissionError()) return;
    if (index > 3 && showSecurityError()) return;
    setDirection(index > activeStep ? "forward" : "backward");
    setFieldError("");
    setShowOverview(true);
    setReviewEditing(false);
    setApplicationStage(1);
    setSignInStage(0);
    setPermissionStage(0);
    setSecurityStage(0);
    setUriDraft("");
    setActiveStep(index);
  }

  function editReviewSection(index: number) {
    setReviewEditing(true);
    setDirection("backward");
    setFieldError("");
    setShowOverview(false);
    setApplicationStage(1);
    setSignInStage(0);
    setPermissionStage(0);
    setSecurityStage(0);
    setActiveStep(index);
  }

  function returnToReview() {
    if (activeStep === 1 && signInStage >= 2 && uriDraft.trim()) {
      const field = signInFields[signInStage];
      onChange(field, [...new Set([...client[field], uriDraft.trim()])]);
      setUriDraft("");
    }
    if (activeStep === 2) {
      for (const field of permissionFields) {
        if (permissionDrafts[field].trim()) {
          onChange(field, [...new Set(normalizePermissionValues(field, [...client[field], permissionDrafts[field]]))]);
        }
      }
      setPermissionDrafts({ scopes: "", roles: "", authorities: "" });
    }
    setDirection("forward");
    setReviewEditing(false);
    setFieldError("");
    setShowOverview(true);
    setActiveStep(4);
  }

  function finishSection(nextIndex: number) {
    if (reviewEditing) returnToReview();
    else goToStep(nextIndex);
  }

  function handleNext(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!hasCapacity || isSubmitting) return;
    if (lastStep) {
      if (!hasReviewErrors) onSubmit();
      return;
    }
    setDirection("forward");
    if (showOverview && activeStep < 4) {
      if (activeStep === 3) {
        const usesCode = client.authorizationGrantTypes.includes("authorization_code");
        const usesService = client.authorizationGrantTypes.includes("client_credentials");
        if (!usesCode || usesService) onClientSetting("requireProofKey", false);
        else if (client.clientAuthenticationMethods.includes("none")) onClientSetting("requireProofKey", true);
      }
      setShowOverview(false);
      return;
    }
    if (activeStep === 0) {
      const error = applicationStage === 1
        ? (client.clientName.trim() ? "" : ClientValidationMessages.clientNameRequired)
        : validateBaseUrl(client.clientOrigin);
      setFieldError(error);
      if (error) return;
      if (applicationStage === 1) {
        setApplicationStage(2);
        return;
      }
      finishSection(1);
      return;
    }
    if (activeStep === 1) {
      const field = signInFields[signInStage];
      const values = signInStage >= 2
        ? [...new Set([...client[field], uriDraft.trim()].filter(Boolean))]
        : client[field];
      const error = validateSignIn(field, values)
        || (signInStage === 1 ? validateSignIn("clientAuthenticationMethods") : "");
      setFieldError(error);
      if (error) return;
      if (signInStage >= 2) onChange(field, values);
      setUriDraft("");
      if (signInStage < signInFields.length - 1) {
        setSignInStage(signInStage + 1);
      } else {
        finishSection(2);
      }
      return;
    }
    if (activeStep === 2) {
      const field = permissionFields[permissionStage];
      const values = [...new Set(normalizePermissionValues(field, [...client[field], permissionDrafts[field]].filter(Boolean)))];
      const error = permissionError(field, values);
      setFieldError(error);
      if (error) return;
      onChange(field, values);
      setPermissionDrafts((drafts) => ({ ...drafts, [field]: "" }));
      if (permissionStage < permissionFields.length - 1) setPermissionStage(permissionStage + 1);
      else finishSection(3);
      return;
    }
    if (activeStep === 3) {
      const error = validateSecurity(securityScreens[securityStage].field);
      setFieldError(error);
      if (error) return;
      if (securityStage < securityScreens.length - 1) setSecurityStage(securityStage + 1);
      else finishSection(4);
      return;
    }
    if (!lastStep) goToStep(activeStep + 1);
  }

  function handleBack() {
    setDirection("backward");
    setFieldError("");
    if (showOverview) {
      goToStep(activeStep - 1);
    } else if (activeStep === 0) {
      if (applicationStage === 1) setShowOverview(true);
      else setApplicationStage(applicationStage - 1);
    } else if (activeStep === 1) {
      if (signInStage >= 2 && uriDraft.trim()) {
        const field = signInFields[signInStage];
        onChange(field, [...new Set([...client[field], uriDraft.trim()])]);
      }
      setUriDraft("");
      if (signInStage === 0) setShowOverview(true);
      else setSignInStage(signInStage - 1);
    } else if (activeStep === 2) {
      if (permissionStage === 0) setShowOverview(true);
      else setPermissionStage(permissionStage - 1);
    } else if (activeStep === 3) {
      if (securityStage === 0) setShowOverview(true);
      else setSecurityStage(securityStage - 1);
    }
  }

  const applicationScreens = [
    { heading: "What should we call your application?", description: "Choose a name you will recognize in your registry, such as Customer portal or Team workspace. It helps you tell your applications apart." },
    { heading: "Where does your application run?", description: "Enter the base address of your application, such as https://app.example.com. We will use it to build your sign-in and sign-out return URLs in the next section." },
  ];
  const securityScreen = securityScreens[securityStage];
  const securityEnabled = securityScreen.kind === "toggle" && (securityScreen.section === "clientSettings" ? client.clientSettings[securityScreen.field] : client.tokenSettings[securityScreen.field]);
  const screen = showOverview ? step : activeStep === 0 ? applicationScreens[applicationStage - 1] : activeStep === 1 ? signInScreens[signInStage] : activeStep === 2 ? permissionScreens[permissionStage] : activeStep === 3 ? securityScreen : step;
  const showingApplicationInput = activeStep === 0 && !showOverview;
  const hasDetailedHelp = !showOverview && ((activeStep === 1 && signInStage < 2) || activeStep === 2 || activeStep === 3);
  const summary = activeStep === 3 ? securityScreen.summary : activeStep === 2 ? permissionScreens[permissionStage].summary : signInScreens[signInStage].summary;

  if (status === "loading") {
    return <div className="client-empty-state">Checking your plan...</div>;
  }

  if (!hasCapacity) {
    return (
      <div className="client-creation-page sunset-page">
        <section className="client-creation-header client-creation-upgrade sunset-surface">
          <div className="client-card-kicker">Client limit reached</div>
          <h1>Upgrade your tier to add more clients</h1>
          <p>You have used all the client slots included in your current tier. Choose a tier with a higher client limit to register another application.</p>
          <div className="client-creation-upgrade-actions">
            <Link to="/subscriptions" className="btn btn-primary">View subscription tiers</Link>
            <Link to="/clients" className="client-creation-cancel">Back to registry</Link>
          </div>
        </section>
      </div>
    );
  }

  return (
    <div className="client-creation-page sunset-page">
      <header className="client-creation-header sunset-surface">
        <div className="client-card-kicker">{isEditMode ? "Manage an application" : "Register an application"}</div>
        <h1>{isEditMode ? "Edit registered client" : "Create a new client"}</h1>
        <p>{isEditMode ? "Review the current settings and choose a section to edit." : "One section at a time. We'll guide you through connecting your application."}</p>
      </header>

      <form className="client-creation-flow sunset-surface" aria-label="Client setup" onSubmit={handleNext} aria-busy={isSubmitting} noValidate>
        <div className="client-creation-progress">
          <div className="client-creation-progress-caption">
            <span>Step {activeStep + 1} of {flowSteps.length}</span>
            <span>{step.title}</span>
          </div>
          <div className="client-creation-progress-track" role="progressbar" aria-label="Client setup progress" aria-valuemin={1} aria-valuemax={flowSteps.length} aria-valuenow={activeStep + 1} aria-valuetext={"Step " + (activeStep + 1) + " of " + flowSteps.length + ": " + step.title}>
            <div className="client-creation-progress-fill" style={{ width: ((activeStep + 1) / flowSteps.length) * 100 + "%" }} />
          </div>
          <nav aria-label="Setup sections">
            <ol className="client-creation-steps">
              {flowSteps.map((item, index) => (
                <li key={item.title}>
                  <button type="button" onClick={() => goToStep(index)} disabled={isSubmitting} aria-current={index === activeStep ? "step" : undefined} className={"client-creation-step" + (index < activeStep ? " is-complete" : "")}>
                    <span className="client-creation-step-number" aria-hidden="true">
                      {index < activeStep ? <svg viewBox="0 0 20 20" fill="none"><path d="m5 10 3 3 7-7" /></svg> : index + 1}
                    </span>
                    <span>{item.title}</span>
                  </button>
                </li>
              ))}
            </ol>
          </nav>
        </div>

        <div key={activeStep + "-" + showOverview + "-" + applicationStage + "-" + signInStage + "-" + permissionStage + "-" + securityStage} className={"client-creation-panel client-creation-panel-" + direction}>
          <div className="client-creation-icon" aria-hidden="true">
            <svg viewBox="0 0 24 24" fill="none"><path d={step.icon} /></svg>
          </div>
          <div className="client-card-kicker">{step.title}</div>
          <h2 ref={headingRef} tabIndex={-1}>{screen.heading}</h2>
          <p className="client-creation-description">{hasDetailedHelp ? summary : screen.description}</p>
          {hasDetailedHelp ? (
            <Popover width={420} position="bottom" withArrow shadow="md" withinPortal trapFocus returnFocus withOverlay overlayProps={{ fixed: true, blur: 3, backgroundOpacity: 0.08 }} classNames={{ dropdown: "client-creation-help-popover" }}>
              <Popover.Target>
                <button type="button" className="client-creation-help-trigger">How does this work?</button>
              </Popover.Target>
              <Popover.Dropdown>
                <p>{screen.description}</p>
              </Popover.Dropdown>
            </Popover>
          ) : null}
          {lastStep ? (
            <ClientCreationReview payload={reviewPayload} baseUrl={reviewBaseUrl} errors={reviewErrors} busy={isSubmitting} onEdit={editReviewSection} />
          ) : showingApplicationInput ? (
            <div className="client-creation-field">
              <TextInput
                label={applicationStage === 1 ? "Application name" : "Application base URL"}
                placeholder={applicationStage === 1 ? "e.g. Customer portal" : "https://app.example.com"}
                value={applicationStage === 1 ? client.clientName : client.clientOrigin}
                error={fieldError}

                onChange={(value) => {
                  onChange(applicationStage === 1 ? "clientName" : "clientOrigin", value);
                  setFieldError("");
                }}
              />
              {applicationStage === 2 ? <p className="client-creation-field-help">Use only the base address here, without a path like /callback. For local development, you can use http://localhost:5173.</p> : null}
            </div>
          ) : activeStep === 1 && !showOverview ? (
            <div className={signInStage < 2 ? "client-creation-choices" : "client-creation-field"}>
              {signInStage < 2 ? (
                <fieldset className="client-creation-choice-list">
                  <legend className="visually-hidden">{signInStage === 0 ? "Authentication methods" : "Grant types"}</legend>
                  {(signInStage === 0 ? [ClientAuthenticationMethods.NONE, ...Object.values(ClientAuthenticationMethods).filter((option) => option.value !== "none")] : Object.values(AuthorizationGrants)).map((option) => {
                    const field = signInStage === 0 ? "clientAuthenticationMethods" : "authorizationGrantTypes";
                    const checked = client[field].includes(option.value);
                    return (
                      <label key={option.value} className={"client-creation-choice" + (checked ? " is-selected" : "")}>
                        <input type="checkbox" checked={checked} disabled={isEditMode} onChange={() => {
                          onChange(field, checked ? client[field].filter((value) => value !== option.value) : [...client[field], option.value]);
                          setFieldError("");
                        }} />
                        <span>
                          <strong>{signInStage === 0 ? authLabels[option.value] : grantLabels[option.value]}</strong>
                          <span>{signInStage === 0 ? <>{option.label}: {authDescriptions[option.value]}</> : grantDescriptions[option.value]}</span>
                        </span>
                      </label>
                    );
                  })}
                </fieldset>
              ) : (
                <>
                  <TagsInput
                    label={signInStage === 2 ? "Sign-in return URLs" : "Sign-out return URLs (optional)"}
                    placeholder={signInStage === 2 ? "/callback" : "/signed-out"}
                    value={client[signInStage === 2 ? "redirectUris" : "postLogoutRedirectUris"]}
                    searchValue={uriDraft}
                    onSearchChange={setUriDraft}
                    onChange={(values) => {
                      onChange(signInStage === 2 ? "redirectUris" : "postLogoutRedirectUris", values);
                      setFieldError("");
                    }}
                    classNames={{ input: "client-select-input", section: "client-select-section", dropdown: "client-select-dropdown", option: "client-select-option", pill: "client-select-pill", pillsList: "client-select-pills-list", inputField: "client-select-input-field" }}

                  />
                  <p className="client-creation-field-help">Press Enter to add more than one address. Paths use <strong>{client.clientOrigin}</strong> as their base.</p>
                  {signInStage === 2 ? <p className="client-creation-field-help">{client.authorizationGrantTypes.includes("authorization_code") ? "At least one return URL is required for Authorization Code." : "A return URL is optional for the grant types you selected."}</p> : null}
                </>
              )}
              {isEditMode && signInStage < 2 ? <p className="client-creation-field-help">Authentication methods and access flows cannot be changed for an existing client. Return URLs can still be edited.</p> : null}
              {fieldError ? <p className="client-creation-error" role="alert">{fieldError}</p> : null}
            </div>
          ) : activeStep === 2 && !showOverview ? (
            <div className="client-creation-field">
              <TagsInput
                label={permissionScreens[permissionStage].label}
                placeholder={permissionScreens[permissionStage].placeholder}
                value={client[permissionFields[permissionStage]]}
                searchValue={permissionDrafts[permissionFields[permissionStage]]}
                onSearchChange={(value) => setPermissionDrafts((drafts) => ({ ...drafts, [permissionFields[permissionStage]]: value }))}
                onChange={(values) => changePermissions(permissionFields[permissionStage], values)}
                classNames={{ input: "client-select-input", section: "client-select-section", dropdown: "client-select-dropdown", option: "client-select-option", pill: "client-select-pill", pillsList: "client-select-pills-list", inputField: "client-select-input-field" }}

              />
              <p className="client-creation-field-help">Type a name and press Enter to add it, or use an example below.</p>
              <div className="client-creation-examples" aria-label="Examples to add">
                {permissionScreens[permissionStage].examples.map((example) => (
                  <button type="button" key={example} onClick={() => changePermissions(permissionFields[permissionStage], [...client[permissionFields[permissionStage]], example])}>
                    <span aria-hidden="true">+</span> {example}
                  </button>
                ))}
              </div>
              {permissionStage === 1 ? <p className="client-creation-field-help">ADMIN is saved as <strong>ROLE_ADMIN</strong>. You can enter it with or without the prefix.</p> : null}
              <p className="client-creation-field-help">
                {Number.isFinite(permissionLimits[permissionFields[permissionStage]])
                  ? Math.max(0, permissionLimits[permissionFields[permissionStage]] - client[permissionFields[permissionStage]].length) + " more " + permissionFields[permissionStage] + " can be added within your current plan."
                  : "Your plan has no limit on the number of " + permissionFields[permissionStage] + "."}
                {permissionStage > 0 ? " Roles and authorities share this allowance." : ""}
              </p>
              {fieldError ? <p className="client-creation-error" role="alert">{fieldError}</p> : null}
            </div>
          ) : activeStep === 3 && !showOverview ? (
            <div className="client-creation-field">
              {securityScreen.kind === "number" ? (
                <TextInput
                  label={securityScreen.label}
                  type="number"
                  inputMode="numeric"
                  min={1}
                  step={1}
                  value={client.tokenSettings[securityScreen.field]}
                  error={fieldError}

                  onChange={(value) => {
                    onTokenSetting(securityScreen.field, value);
                    setFieldError("");
                  }}
                />
              ) : (
                <label className={"client-creation-choice" + (securityEnabled ? " is-selected" : "")}>
                  <input type="checkbox" checked={securityEnabled} onChange={(event) => {
                    if (securityScreen.section === "clientSettings") onClientSetting(securityScreen.field, event.currentTarget.checked);
                    else onTokenSetting(securityScreen.field, event.currentTarget.checked);
                    setFieldError("");
                  }} />
                  <span>
                    <strong>{securityScreen.label}</strong>
                    <span>{securityEnabled ? "Enabled" : "Disabled"}</span>
                  </span>
                </label>
              )}
              {securityScreen.field === "requireProofKey" ? (
                <p className="client-creation-field-help">
                  {client.authorizationGrantTypes.includes("client_credentials")
                    ? "Client Credentials is enabled. Leave PKCE off for this configuration."
                    : !client.authorizationGrantTypes.includes("authorization_code")
                      ? "PKCE is only used with Authorization Code. Leave it off for the grant types selected."
                      : client.clientAuthenticationMethods.includes("none")
                        ? "Your application uses no client secret. PKCE must stay enabled for Authorization Code."
                        : "Your sign-in library must support PKCE when this is enabled."}
                </p>
              ) : null}
              {(securityScreen.field === "refreshTokenTimeToLive" || securityScreen.field === "reuseRefreshTokens") && !client.authorizationGrantTypes.includes("refresh_token") ? (
                <p className="client-creation-field-help">You have not enabled Refresh Token. This setting will only be used if you enable that grant.</p>
              ) : null}
              {securityScreen.field === "authorizationCodeTimeToLive" && !client.authorizationGrantTypes.includes("authorization_code") ? (
                <p className="client-creation-field-help">You have not enabled Authorization Code. This lifetime will only be used if you enable that grant.</p>
              ) : null}
              {securityScreen.kind === "toggle" && fieldError ? <p className="client-creation-error" role="alert">{fieldError}</p> : null}
            </div>
          ) : (
            <div className="client-creation-outline">
              <h3>{lastStep ? "Your final check" : "What we'll cover"}</h3>
              <ul>{step.includes.map((item) => <li key={item}>{item}</li>)}</ul>
            </div>
          )}
          {lastStep && submitError ? <p className="client-creation-submit-error" role="alert">{submitError}</p> : null}
        </div>

        <footer className="client-creation-actions">
          <div>
            {activeStep > 0 || !showOverview ? <Button type="button" variant="secondary" disabled={isSubmitting} onClick={handleBack}>Back</Button> : <Link to="/clients" className="client-creation-cancel">Cancel</Link>}
          </div>
          <div className="client-creation-primary-actions">
            {reviewEditing ? <button type="button" className="client-creation-cancel" onClick={returnToReview}>Return to review</button> : null}
            {lastStep ? (
              <Button type="submit" disabled={isSubmitting || hasReviewErrors}>{isSubmitting ? (isEditMode ? "Saving..." : "Creating...") : (isEditMode ? "Save changes" : "Create client")}</Button>
            ) : (
              <Button type="submit">{showOverview ? "Begin" : "Next"} <span aria-hidden="true">&rarr;</span></Button>
            )}
          </div>
        </footer>

      </form>
    </div>
  );
}

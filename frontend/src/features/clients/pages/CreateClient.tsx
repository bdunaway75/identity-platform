import { useEffect, useMemo, useRef, useState } from "react";
import { useLocation, useNavigate, useParams } from "react-router-dom";
import ClientCreationFlow from "../components/ClientCreationFlow";
import { createRegisteredClient } from "../types/RegisteredClientDto";
import type {
  RegisteredClientClientSettings,
  RegisteredClientDto,
  RegisteredClientTokenSettings,
} from "../types/RegisteredClientDto";
import type {
  RegisteredClientApiPayload,
  RegisteredClientBaseFields,
  RegisteredClientClientSettingFieldName,
  RegisteredClientFieldName,
  RegisteredClientResponseLike,
  RegisteredClientTokenSettingFieldName,
  RegisteredClientValidationErrors,
} from "../types/RegisteredClientForm";
import { ClientValidationMessages } from "../constants/ClientValidationMessages";
import { createClient, updateClient } from "../services/clients";
import { fetchRegisteredClient } from "../services/platform";
import { useSubscription } from "../../subscriptions/context/SubscriptionContext";
import "../styles/Clients.css";

const REQUIRED_REDIRECT_GRANTS = new Set(["authorization_code"]);
const ALLOWED_URL_PROTOCOLS = new Set(["http:", "https:"]);
const URL_LIKE_SCHEME_PATTERN = /^[a-z][a-z0-9+.-]*:/i;
const SPRING_CLIENT_SETTINGS_KEYS = {
  requireProofKey: "settings.client.require-proof-key",
  requireAuthorizationConsent: "settings.client.require-authorization-consent",
} as const;
type CreateClientLocationState = {
  registeredClient?: RegisteredClientResponseLike | null;
} | null;

function getErrorMessage(error: unknown, fallback: string): string {
  return error instanceof Error && error.message ? error.message : fallback;
}

function normalizeOrigin(originInput: string): string {
  const trimmed = originInput.trim();

  if (!trimmed) {
    return "";
  }

  const candidate = /^https?:\/\//i.test(trimmed) ? trimmed : `https://${trimmed}`;

  try {
    return new URL(candidate).origin;
  } catch {
    return "";
  }
}

function isValidAbsoluteUrl(value: string): boolean {
  try {
    const parsed = new URL(value);
    return ALLOWED_URL_PROTOCOLS.has(parsed.protocol);
  } catch {
    return false;
  }
}

function isValidOrigin(value: string): boolean {
  if (!value) {
    return false;
  }

  try {
    const parsed = new URL(value);
    return ALLOWED_URL_PROTOCOLS.has(parsed.protocol) && parsed.origin === value;
  } catch {
    return false;
  }
}

function hasWhitespace(value: string): boolean {
  return /\s/.test(value);
}

function validateOriginInput(originInput: string): string {
  const trimmed = originInput.trim();

  if (!trimmed) {
    return ClientValidationMessages.baseUrlRequired;
  }

  if (hasWhitespace(trimmed)) {
    return ClientValidationMessages.baseUrlNoSpaces;
  }

  const candidate = /^https?:\/\//i.test(trimmed) ? trimmed : `https://${trimmed}`;

  try {
    const parsed = new URL(candidate);
    const hasExtraPath = parsed.pathname && parsed.pathname !== "/";

    if (!ALLOWED_URL_PROTOCOLS.has(parsed.protocol)) {
      return ClientValidationMessages.baseUrlProtocol;
    }

    if (parsed.username || parsed.password || parsed.search || parsed.hash || hasExtraPath) {
      return ClientValidationMessages.baseUrlOnly;
    }

    return "";
  } catch {
    return ClientValidationMessages.baseUrlRequired;
  }
}

function validateUriInput(rawValue: string, origin: string): string {
  const trimmed = rawValue.trim();

  if (!trimmed) {
    return ClientValidationMessages.urlEmpty;
  }

  if (hasWhitespace(trimmed)) {
    return ClientValidationMessages.urlNoSpaces;
  }

  if (/^https?:\/\//i.test(trimmed)) {
    return isValidAbsoluteUrl(trimmed) ? "" : ClientValidationMessages.urlAbsolute;
  }

  if (URL_LIKE_SCHEME_PATTERN.test(trimmed)) {
    return ClientValidationMessages.urlHttpOnly;
  }

  if (!trimmed.startsWith("/")) {
    return ClientValidationMessages.urlPathOrAbsolute;
  }

  const builtValue = buildUri(origin, trimmed);
  return isValidAbsoluteUrl(builtValue) ? "" : ClientValidationMessages.urlResolvable;
}

function validateUriList(
  rawValues: string[],
  resolvedValues: string[],
  fieldLabel: string,
  origin: string
): string {
  if (rawValues.length !== resolvedValues.length) {
    return ClientValidationMessages.invalidEntries(fieldLabel);
  }

  const invalidValues = rawValues
    .map((value) => ({ value, error: validateUriInput(value, origin) }))
    .filter((result) => result.error);

  if (invalidValues.length === 0) {
    return "";
  }

  const [{ value, error }] = invalidValues;
  return ClientValidationMessages.invalidEntryDetails(fieldLabel, error, value);
}

function buildUri(origin: string, value: string): string {
  const trimmed = value.trim();

  if (!trimmed) {
    return "";
  }

  if (/^https?:\/\//i.test(trimmed)) {
    return trimmed;
  }

  if (!origin) {
    return trimmed;
  }

  const normalizedPath = trimmed.startsWith("/") ? trimmed : `/${trimmed}`;
  return `${origin}${normalizedPath}`;
}

function sanitizeTagValues(values: string[] | null | undefined): string[] {
  return [...new Set(normalizeArray(values).map((value) => value.trim()).filter(Boolean))];
}

function sanitizeRoleValues(values: string[] | null | undefined): string[] {
  return sanitizeTagValues(values).map((value) => {
    const normalizedValue = value.toUpperCase();
    return normalizedValue.startsWith("ROLE_") ? normalizedValue : `ROLE_${normalizedValue}`;
  });
}

function normalizeArray<T>(value: T[] | null | undefined): T[] {
  return Array.isArray(value) ? value : [];
}

function toBoolean(value: unknown, fallback = false): boolean {
  return typeof value === "boolean" ? value : fallback;
}

function toStringNumber(value: unknown, fallback: string): string {
  const parsed = Number.parseInt(String(value ?? ""), 10);
  return Number.isFinite(parsed) ? String(parsed) : fallback;
}

function durationToMinuteString(value: unknown, fallback: string): string {
  const normalized = String(value ?? "").trim();
  if (!normalized) {
    return fallback;
  }

  if (/^\d+$/.test(normalized)) {
    return normalized;
  }

  const match = normalized.match(/^P(?:(\d+)D)?(?:T(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?)?$/i);
  if (!match) {
    return fallback;
  }

  const [, days = "0", hours = "0", minutes = "0", seconds = "0"] = match;
  const totalMinutes =
    Number.parseInt(days, 10) * 1440 +
    Number.parseInt(hours, 10) * 60 +
    Number.parseInt(minutes, 10) +
    Math.floor(Number.parseInt(seconds, 10) / 60);

  return String(totalMinutes);
}

function extractOriginFromUris(values: string[] | null | undefined): string {
  for (const value of normalizeArray(values)) {
    try {
      const parsed = new URL(String(value ?? "").trim());
      if (ALLOWED_URL_PROTOCOLS.has(parsed.protocol)) {
        return parsed.origin;
      }
    } catch {
      continue;
    }
  }

  return "";
}

function toEditableUri(value: unknown, origin: string): string {
  const trimmed = String(value ?? "").trim();
  if (!trimmed) {
    return "";
  }

  try {
    const parsed = new URL(trimmed);
    if (origin && parsed.origin === origin) {
      const path = `${parsed.pathname || ""}${parsed.search || ""}${parsed.hash || ""}`;
      return path || "/";
    }
    return parsed.toString();
  } catch {
    return trimmed;
  }
}

function deserializeRegisteredClientToForm(
  client: RegisteredClientResponseLike | null | undefined
): RegisteredClientDto {
  const defaultClient = createRegisteredClient();
  const authorities = sanitizeTagValues(client?.authorities);
  const roles = sanitizeRoleValues(client?.roles);
  const authorityScopeSet = new Set([...authorities, ...roles].map((value) => value.toUpperCase()));
  const redirectUris = sanitizeTagValues(client?.redirectUris);
  const postLogoutRedirectUris = sanitizeTagValues(client?.postLogoutRedirectUris);
  const clientOrigin =
    extractOriginFromUris(redirectUris) || extractOriginFromUris(postLogoutRedirectUris);
  const clientSettings = (client?.clientSettings ?? {}) as Partial<RegisteredClientClientSettings> & Record<string, unknown>;
  const tokenSettings = (client?.tokenSettings ?? {}) as Partial<RegisteredClientTokenSettings> & Record<string, unknown>;

  return {
    clientName: String(client?.clientName ?? "").trim(),
    clientOrigin,
    clientAuthenticationMethods: sanitizeTagValues(client?.clientAuthenticationMethods),
    authorizationGrantTypes: sanitizeTagValues(client?.authorizationGrantTypes),
    authorities,
    roles,
    redirectUris: redirectUris.map((value) => toEditableUri(value, clientOrigin)),
    postLogoutRedirectUris: postLogoutRedirectUris.map((value) => toEditableUri(value, clientOrigin)),
    scopes: sanitizeTagValues(client?.scopes).filter((scope) => !authorityScopeSet.has(scope.toUpperCase())),
    tokenSettings: {
      accessTokenTimeToLive: durationToMinuteString(
        tokenSettings.accessTokenTimeToLive ?? tokenSettings.accessTokenTimeToLiveMinutes,
        defaultClient.tokenSettings.accessTokenTimeToLive
      ),
      refreshTokenTimeToLive: durationToMinuteString(
        tokenSettings.refreshTokenTimeToLive ?? tokenSettings.refreshTokenTimeToLiveMinutes,
        defaultClient.tokenSettings.refreshTokenTimeToLive
      ),
      authorizationCodeTimeToLive: durationToMinuteString(
        tokenSettings.authorizationCodeTimeToLive ?? tokenSettings.authorizationCodeTimeToLiveMinutes,
        defaultClient.tokenSettings.authorizationCodeTimeToLive
      ),
      reuseRefreshTokens: toBoolean(
        tokenSettings.reuseRefreshTokens,
        defaultClient.tokenSettings.reuseRefreshTokens
      ),
    },
    clientSettings: {
      requireProofKey: toBoolean(
        clientSettings.requireProofKey ??
          clientSettings[SPRING_CLIENT_SETTINGS_KEYS.requireProofKey],
        defaultClient.clientSettings.requireProofKey
      ),
      requireAuthorizationConsent: toBoolean(
        clientSettings.requireAuthorizationConsent ??
          clientSettings[SPRING_CLIENT_SETTINGS_KEYS.requireAuthorizationConsent],
        defaultClient.clientSettings.requireAuthorizationConsent
      ),
    },
  };
}

function buildPayload(client: RegisteredClientDto): RegisteredClientApiPayload {
  const normalizedOrigin = normalizeOrigin(client.clientOrigin);
  const redirectUris = sanitizeTagValues(client.redirectUris).map((value) => buildUri(normalizedOrigin, value));
  const postLogoutRedirectUris = sanitizeTagValues(client.postLogoutRedirectUris).map((value) => buildUri(normalizedOrigin, value));

  return {
    clientId: null,
    clientIdIssuedAt: null,
    clientSecret: null,
    clientSecretExpiresAt: null,
    clientName: client.clientName.trim(),
    clientAuthenticationMethods: sanitizeTagValues(client.clientAuthenticationMethods),
    authorizationGrantTypes: sanitizeTagValues(client.authorizationGrantTypes),
    redirectUris,
    postLogoutRedirectUris,
    scopes: sanitizeTagValues(client.scopes),
    authorities: sanitizeTagValues(client.authorities),
    roles: sanitizeRoleValues(client.roles),
    clientSettings: {
      requireProofKey: client.clientSettings.requireProofKey,
      requireAuthorizationConsent: client.clientSettings.requireAuthorizationConsent,
    },
    tokenSettings: {
      accessTokenTimeToLive: Number(client.tokenSettings.accessTokenTimeToLive),
      refreshTokenTimeToLive: Number(client.tokenSettings.refreshTokenTimeToLive),
      authorizationCodeTimeToLive: Number(client.tokenSettings.authorizationCodeTimeToLive),
      reuseRefreshTokens: client.tokenSettings.reuseRefreshTokens,
    },
  };
}

function validateClient(
  client: RegisteredClientDto
): { errors: RegisteredClientValidationErrors; payload: RegisteredClientApiPayload } {
  const payload = buildPayload(client);
  const normalizedOrigin = normalizeOrigin(client.clientOrigin);
  const errors: RegisteredClientValidationErrors = {};

  if (!payload.clientName) {
    errors.clientName = ClientValidationMessages.clientNameRequired;
  }

  const clientOriginError = validateOriginInput(client.clientOrigin);
  if (clientOriginError || !normalizedOrigin || !isValidOrigin(normalizedOrigin)) {
    errors.clientOrigin = clientOriginError || ClientValidationMessages.baseUrlOnly;
  }

  if (payload.clientAuthenticationMethods.length === 0) {
    errors.clientAuthenticationMethods = ClientValidationMessages.authMethodRequired;
  }

  if (payload.authorizationGrantTypes.length === 0) {
    errors.authorizationGrantTypes = ClientValidationMessages.grantTypeRequired;
  }

  if (payload.scopes.length === 0) {
    errors.scopes = ClientValidationMessages.scopesRequired;
  }

  if (payload.scopes.some((scope) => !/^[\x21\x23-\x5B\x5D-\x7E]+$/.test(scope))) {
    errors.scopes = "Use scope names without spaces, quotation marks, or backslashes, such as reports:read.";
  }

  if (payload.authorizationGrantTypes.some((grant) => REQUIRED_REDIRECT_GRANTS.has(grant)) && payload.redirectUris.length === 0) {
    errors.redirectUris = ClientValidationMessages.redirectRequired;
  }

  const redirectUriError = validateUriList(client.redirectUris, payload.redirectUris, "Redirect URLs", normalizedOrigin);
  if (redirectUriError) {
    errors.redirectUris = redirectUriError;
  }

  const postLogoutRedirectUriError = validateUriList(
    client.postLogoutRedirectUris,
    payload.postLogoutRedirectUris,
    "Sign-out redirect URLs",
    normalizedOrigin
  );
  if (postLogoutRedirectUriError) {
    errors.postLogoutRedirectUris = postLogoutRedirectUriError;
  }

  if (payload.authorizationGrantTypes.includes("client_credentials") && payload.clientAuthenticationMethods.includes("none")) {
    errors.clientAuthenticationMethods = ClientValidationMessages.clientCredentialsNone;
  }

  if (payload.clientAuthenticationMethods.includes("none") && payload.authorizationGrantTypes.includes("authorization_code") && !payload.clientSettings.requireProofKey) {
    errors.requireProofKey = ClientValidationMessages.publicClientPkce;
  }

  if (payload.clientSettings.requireProofKey && !payload.authorizationGrantTypes.includes("authorization_code")) {
    errors.requireProofKey = "PKCE is only used with Authorization Code. Turn it off for the selected grant types.";
  } else if (payload.clientSettings.requireProofKey && payload.authorizationGrantTypes.includes("client_credentials")) {
    errors.requireProofKey = "Turn off PKCE when Client Credentials is enabled.";
  }

  for (const [name, value] of Object.entries(payload.tokenSettings) as Array<
    [keyof RegisteredClientApiPayload["tokenSettings"], RegisteredClientApiPayload["tokenSettings"][keyof RegisteredClientApiPayload["tokenSettings"]]]
  >) {
    if (typeof value === "number" && (!Number.isInteger(value) || value < 1)) {
      errors[name] = ClientValidationMessages.positiveWholeNumber;
    }
  }

  return { errors, payload };
}

export default function CreateClient() {
  const { registeredClientId = "" } = useParams();
  const location = useLocation();
  const locationState = location.state as CreateClientLocationState;
  const navigate = useNavigate();
  const isEditMode = Boolean(registeredClientId);
  const seededRegisteredClient = useMemo<RegisteredClientResponseLike | null>(() => {
    const candidate = locationState?.registeredClient;
    if (!candidate || typeof candidate !== "object") {
      return null;
    }

    return String(candidate.id ?? "") === registeredClientId ? candidate : null;
  }, [locationState, registeredClientId]);
  const [client, setClient] = useState<RegisteredClientDto>(createRegisteredClient);
  const [initialClient, setInitialClient] = useState<RegisteredClientDto>(createRegisteredClient);
  const [isLoadingClient, setIsLoadingClient] = useState(isEditMode);
  const [loadError, setLoadError] = useState("");
  const [isSubmitting, setIsSubmitting] = useState(false);
  const submissionInFlight = useRef(false);
  const [submitError, setSubmitError] = useState("");
  const { limits, usage } = useSubscription();
  const baselineScopeCount = initialClient.scopes.length;
  const baselineAuthorityCount = initialClient.authorities.length;
  const baselineRoleCount = initialClient.roles.length;
  const otherScopeUsage = Math.max(0, Number(usage.globalScopes || 0) - baselineScopeCount);
  const scopeLimit = Number(limits.globalScopes || 0);
  const maxCurrentScopeCount = scopeLimit > 0 ? Math.max(0, scopeLimit - otherScopeUsage) : Number.POSITIVE_INFINITY;
  const otherAccessUsage = Math.max(
    0,
    Number(usage.globalAuthorities || 0) + Number(usage.roles || 0) - baselineAuthorityCount - baselineRoleCount
  );
  const accessLimit = Number(limits.globalAuthorities || 0);
  const maxCurrentAccessCount = accessLimit > 0 ? Math.max(0, accessLimit - otherAccessUsage) : Number.POSITIVE_INFINITY;
  const maxAuthorityCount = Number.isFinite(maxCurrentAccessCount)
    ? Math.max(0, maxCurrentAccessCount - client.roles.length)
    : Number.POSITIVE_INFINITY;
  const maxRoleCount = Number.isFinite(maxCurrentAccessCount)
    ? Math.max(0, maxCurrentAccessCount - client.authorities.length)
    : Number.POSITIVE_INFINITY;

  useEffect(() => {
    let isMounted = true;

    if (!isEditMode) {
      const emptyClient = createRegisteredClient();
      setClient(emptyClient);
      setInitialClient(emptyClient);
      setIsLoadingClient(false);
      setLoadError("");
      return () => {
        isMounted = false;
      };
    }

    const hydrateClient = async () => {
      setIsLoadingClient(true);
      setLoadError("");

      try {
        const response = seededRegisteredClient ?? await fetchRegisteredClient(registeredClientId);
        if (!isMounted) {
          return;
        }

        const nextClient = deserializeRegisteredClientToForm(response);
        setClient(nextClient);
        setInitialClient(nextClient);
      } catch (error) {
        if (!isMounted) {
          return;
        }

        setLoadError(getErrorMessage(error, "Unable to load the registered client."));
      } finally {
        if (isMounted) {
          setIsLoadingClient(false);
        }
      }
    };

    hydrateClient();

    return () => {
      isMounted = false;
    };
  }, [isEditMode, registeredClientId, seededRegisteredClient]);

  function updateField<K extends RegisteredClientFieldName>(
    fieldName: K,
    value: RegisteredClientBaseFields[K]
  ) {
    setSubmitError("");
    setClient((prev) => ({
      ...prev,
      [fieldName]: value,
    }));
  }

  function updateTokenSetting<K extends RegisteredClientTokenSettingFieldName>(
    fieldName: K,
    value: RegisteredClientTokenSettings[K]
  ) {
    setSubmitError("");
    setClient((prev) => ({
      ...prev,
      tokenSettings: {
        ...prev.tokenSettings,
        [fieldName]: value,
      },
    }));
  }

  function updateClientSetting<K extends RegisteredClientClientSettingFieldName>(
    fieldName: K,
    value: RegisteredClientClientSettings[K]
  ) {
    setSubmitError("");
    setClient((prev) => ({
      ...prev,
      clientSettings: {
        ...prev.clientSettings,
        [fieldName]: value,
      },
    }));
  }

  function handleSubmit() {
    if (submissionInFlight.current) return;

    const result = validateClient(client);
    setSubmitError("");

    if (Object.keys(result.errors).length > 0) {
      return;
    }

    submissionInFlight.current = true;
    setIsSubmitting(true);
    const action = isEditMode
      ? updateClient(registeredClientId, result.payload)
      : createClient(result.payload);

    action
      .then((response) => {
        const nextClientId = response?.clientId ?? "";
        const nextClientSecret = response?.clientSecret ?? "";

        if (isEditMode) {
          const nextClient = deserializeRegisteredClientToForm(response);
          setClient(nextClient);
          setInitialClient(nextClient);
          navigate("/success", {
            replace: true,
            state: {
              kicker: "Client Updated",
              title: response?.clientName || "Registered client",
              identifier: nextClientId,
              message: "The registered client has been updated and the registry cache has been refreshed.",
              redirectTo: "/home",
              returnLabel: "Go to dashboard",
            },
          });
          return;
        }

        navigate("/success", {
          replace: true,
          state: {
            kicker: "Client Created",
            title: response?.clientName || "Registered client",
            identifier: nextClientId,
            detailLabel: nextClientSecret ? "Client Secret" : "",
            detailValue: nextClientSecret,
            message: nextClientSecret
              ? "Save the client ID and secret now. The secret is only shown at creation time."
              : "The registered client has been created successfully.",
            redirectTo: "/home",
            returnLabel: "Go to dashboard",
          },
        });
      })
      .catch((error: unknown) => {
        setSubmitError(getErrorMessage(error, `Unable to ${isEditMode ? "update" : "create"} client.`));
      })
      .finally(() => {
        submissionInFlight.current = false;
        setIsSubmitting(false);
      });
  }

  if (isLoadingClient) {
    return (
      <div className="client-empty-state">Loading registered client...</div>
    );
  }

  if (loadError) {
    return (
      <div className="client-submit-message">{loadError}</div>
    );
  }

  return (
    <ClientCreationFlow
      key={registeredClientId || "new"}
      isEditMode={isEditMode}
      client={client}
      reviewPayload={buildPayload(client)}
      reviewBaseUrl={normalizeOrigin(client.clientOrigin)}
      validationErrors={validateClient(client).errors}
      isSubmitting={isSubmitting}
      submitError={submitError}
      onSubmit={handleSubmit}
      onChange={updateField}
      validateBaseUrl={validateOriginInput}
      onClientSetting={updateClientSetting}
      onTokenSetting={updateTokenSetting}
      validateSecurity={(field) => validateClient(client).errors[field] ?? ""}
      permissionLimits={{ scopes: maxCurrentScopeCount, roles: maxRoleCount, authorities: maxAuthorityCount }}
      normalizePermissionValues={(field, values) => field === "roles" ? sanitizeRoleValues(values) : sanitizeTagValues(values)}
      validatePermissions={(field, values) => validateClient({ ...client, [field]: values }).errors[field] ?? ""}
      validateSignIn={(field, values) => validateClient(values ? { ...client, [field]: values } : client).errors[field] ?? ""}
    />
  );
}

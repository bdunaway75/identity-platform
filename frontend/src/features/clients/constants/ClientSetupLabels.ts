export const authLabels: Record<string, string> = {
  none: "Browser or mobile app without a secret",
  client_secret_basic: "Backend using an application password",
  client_secret_post: "Backend sending its password in the request body",
  client_secret_jwt: "Backend proving its identity with a shared-secret signature",
  private_key_jwt: "Backend proving its identity with a private key",
  tls_client_auth: "Backend identifying itself with a trusted client certificate",
  self_signed_tls_client_auth: "Backend identifying itself with a self-signed certificate",
};

export const grantLabels: Record<string, string> = {
  authorization_code: "Sign users in with Identity Platform",
  refresh_token: "Renew access without another sign-in",
  client_credentials: "Connect a backend service without user sign-in",
};

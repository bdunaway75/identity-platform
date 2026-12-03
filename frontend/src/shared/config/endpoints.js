const APP_CONFIG = {
  authServerOrigin: import.meta.env.DEV
    ? "http://localhost:8080"
    : "https://identificationplatform.com",
  frontendOrigin: import.meta.env.DEV
    ? "http://localhost:5173"
    : "https://identificationplatform.com",
  oidcClientId: "identity-platform",
  betaMode: false,
};

const platformBaseEndpoint = `${APP_CONFIG.authServerOrigin}/platform`;
const registeredClientBaseEndpoint = `${platformBaseEndpoint}/api`;

export const APP_ENDPOINTS = {
  origins: {
    authServer: APP_CONFIG.authServerOrigin,
    frontend: APP_CONFIG.frontendOrigin,
  },
  oidc: {
    authority: APP_CONFIG.authServerOrigin,
    clientId: APP_CONFIG.oidcClientId,
    redirectUri: `${APP_CONFIG.frontendOrigin}/callback`,
    postLogoutRedirectUri: `${APP_CONFIG.frontendOrigin}/app/login`,
  },
  platform: {
    demoAccessCode: `${platformBaseEndpoint}/demo-access-code`,
    subscriptionPortal: `${platformBaseEndpoint}/subscription/portal`,
    registeredClients: {
      base: registeredClientBaseEndpoint,
      create: `${registeredClientBaseEndpoint}/create`,
      users: `${registeredClientBaseEndpoint}/users`,
      tokens: `${registeredClientBaseEndpoint}/tokens`,
      dashboard: `${registeredClientBaseEndpoint}/dashboard`,
      tiers: `${registeredClientBaseEndpoint}/tiers`,
      recentActivity: `${registeredClientBaseEndpoint}/recent-user-activity`,
      adminDashboard: `${registeredClientBaseEndpoint}/admin/dashboard`,
    },
  },
};

export const APP_FLAGS = {
  betaMode: APP_CONFIG.betaMode,
};

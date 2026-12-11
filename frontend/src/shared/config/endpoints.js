// Vite's dev server uses local services; production builds use the deployed site.
const authServerOrigin = import.meta.env.DEV
  ? "http://localhost:8080"
  : "https://identificationplatform.com";
const frontendOrigin = import.meta.env.DEV ? "http://localhost:5173" : authServerOrigin;
const platformBaseEndpoint = `${authServerOrigin}/platform`;
const registeredClientBaseEndpoint = `${platformBaseEndpoint}/api`;

export const APP_ENDPOINTS = {
  origins: {
    authServer: authServerOrigin,
    frontend: frontendOrigin,
  },
  oidc: {
    authority: authServerOrigin,
    clientId: "identity-platform",
    redirectUri: `${frontendOrigin}/callback`,
    postLogoutRedirectUri: `${frontendOrigin}/app/login`,
  },
  platform: {
    demoAccessCode: `${platformBaseEndpoint}/demo-access-code`,
    subscriptionPortal: `${platformBaseEndpoint}/subscription/portal`,
    adminTiers: `${registeredClientBaseEndpoint}/admin/tiers`,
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
  betaMode: false,
};

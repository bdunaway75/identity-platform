import { UserManager, WebStorageStateStore } from "oidc-client-ts";
import { APP_ENDPOINTS } from "../../../shared/config/endpoints";

export const userManager = new UserManager({
  userStore: new WebStorageStateStore({ store: window.localStorage }),
  authority: APP_ENDPOINTS.oidc.authority,
  client_id: APP_ENDPOINTS.oidc.clientId,
  redirect_uri: APP_ENDPOINTS.oidc.redirectUri,
  post_logout_redirect_uri: APP_ENDPOINTS.oidc.postLogoutRedirectUri,
  response_type: "code",
  scope: "openid",
  automaticSilentRenew: true,
  fetchRequestCredentials: "include",
  monitorSession: false,
  loadUserInfo: false,
});
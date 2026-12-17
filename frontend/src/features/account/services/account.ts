import { authenticatedFetch, getValidAccessToken } from "../../auth/services/session";
import { clearDashboardCache } from "../../clients/services/platform";
import { APP_ENDPOINTS } from "../../../shared/config/endpoints";
import type { Account, AccountName, SignInChange } from "../types/Account";

async function request(method: string, path = "", data?: AccountName | SignInChange): Promise<Response> {
  const token = await getValidAccessToken("Sign in to manage your account.");
  const response = await authenticatedFetch(APP_ENDPOINTS.platform.account + path, {
    method,
    headers: {
      Authorization: `Bearer ${token}`,
      ...(data && { "Content-Type": "application/json" }),
    },
    body: data && JSON.stringify(data),
  });
  if (!response.ok) {
    const error = await response.json().catch(() => null);
    throw new Error(error?.message || "We couldn't update your account. Please try again.");
  }
  return response;
}

export async function fetchAccount(): Promise<Account> {
  return (await request("GET")).json();
}

export async function saveName(name: AccountName) {
  await request("PATCH", "", name);
  clearDashboardCache();
}

export async function changeSignIn(change: SignInChange): Promise<string | null> {
  const response = await request("POST", "/sign-in", change);
  return response.status === 204 ? null : (await response.json()).url;
}

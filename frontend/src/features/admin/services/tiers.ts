import { authenticatedFetch, getValidAccessToken } from "../../auth/services/session";
import { APP_ENDPOINTS } from "../../../shared/config/endpoints";
import { clearPlatformApiCache } from "../../clients/services/platform";
import { clearSubscriptionTierCache } from "../../subscriptions/services/subscription";
import type { PlatformUserTierDto, PlatformUserTierResponse } from "../../subscriptions/types/PlatformUserTierDto";

async function readTierError(response: Response, fallback: string): Promise<string> {
    const body = await response.text();
    if (!body.trim()) {
        return fallback;
    }
    try {
        const parsed = JSON.parse(body);
        return parsed.message || parsed.detail || parsed.error || fallback;
    } catch {
        return body;
    }
}

function clearTierCaches() {
    clearPlatformApiCache();
    clearSubscriptionTierCache();
}

export async function fetchAdminTiers(): Promise<PlatformUserTierResponse[]> {
    const accessToken = await getValidAccessToken("Missing access token for admin tier lookup.");
    const response = await authenticatedFetch(APP_ENDPOINTS.platform.adminTiers, {
        method: "GET",
        headers: { Accept: "application/json", Authorization: `Bearer ${accessToken}` },
    });
    if (!response.ok) {
        throw new Error(await readTierError(response, `Tier lookup failed with status ${response.status}.`));
    }
    return await response.json();
}

async function saveTier(id: string | null, tier: PlatformUserTierDto): Promise<PlatformUserTierResponse> {
    const accessToken = await getValidAccessToken("Missing access token for tier save.");
    const payload: PlatformUserTierDto = {
        name: tier.name.trim(),
        active: tier.active,
        price: tier.price,
        description: tier.description,
        tierOrder: tier.tierOrder,
        allowedNumberOfRegisteredClients: tier.allowedNumberOfRegisteredClients,
        allowedNumberOfGlobalUsers: tier.allowedNumberOfGlobalUsers,
        allowedNumberOfGlobalScopes: tier.allowedNumberOfGlobalScopes,
        allowedNumberOfGlobalAuthorities: tier.allowedNumberOfGlobalAuthorities,
    };
    const endpoint = id ? `${APP_ENDPOINTS.platform.adminTiers}/${encodeURIComponent(id)}` : APP_ENDPOINTS.platform.adminTiers;
    const response = await authenticatedFetch(endpoint, {
        method: id ? "PUT" : "POST",
        headers: {
            Accept: "application/json",
            "Content-Type": "application/json",
            Authorization: `Bearer ${accessToken}`,
        },
        body: JSON.stringify(payload),
    });
    if (!response.ok) {
        throw new Error(await readTierError(response, `Tier save failed with status ${response.status}.`));
    }
    clearTierCaches();
    return await response.json();
}

export function createTier(tier: PlatformUserTierDto): Promise<PlatformUserTierResponse> {
    return saveTier(null, tier);
}

export function updateTier(id: string, tier: PlatformUserTierDto): Promise<PlatformUserTierResponse> {
    return saveTier(id, tier);
}

export async function synchronizeTiers(): Promise<string> {
    const accessToken = await getValidAccessToken("Missing access token for tier synchronization.");
    const response = await authenticatedFetch(`${APP_ENDPOINTS.platform.adminTiers}/synchronize`, {
        method: "POST",
        headers: { Authorization: `Bearer ${accessToken}` },
    });
    // A partial synchronization can update some price IDs even when another tier fails.
    clearTierCaches();
    if (!response.ok) {
        throw new Error(await readTierError(response, `Tier synchronization failed with status ${response.status}.`));
    }
    return await response.text();
}
package io.github.blakedunaway.billing.model;

import io.github.blakedunaway.authserver.business.model.user.PlatformUserTier;

import java.util.UUID;

public record PlatformUserTierState(UUID id, UUID tierId) {

    public boolean isOnTier(final PlatformUserTier tier) {
        return tier != null && tierId != null && tierId.equals(tier.getId());
    }
}

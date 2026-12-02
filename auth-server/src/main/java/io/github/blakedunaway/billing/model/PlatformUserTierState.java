package io.github.blakedunaway.billing.model;

import io.github.blakedunaway.authserver.business.model.user.PlatformUserTier;

import java.util.UUID;

public record PlatformUserTierState(UUID id, Integer tierOrder) {

    public boolean isOnTier(final PlatformUserTier tier) {
        return tier != null && tierOrder != null && tierOrder == tier.getTierOrder();
    }
}

package io.github.blakedunaway.billing.model;

import io.github.blakedunaway.authserver.business.model.user.PlatformUserTier;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor(access = AccessLevel.PROTECTED)
public abstract class StripeEventContext {

    private final StripeEventMetaData receivedMetadata;

    private final PlatformUserTierState currentPlatformUser;

    private final PlatformUserTier targetTier;

    public boolean noop() {
        return currentPlatformUser != null && currentPlatformUser.isOnTier(targetTier);
    }

}

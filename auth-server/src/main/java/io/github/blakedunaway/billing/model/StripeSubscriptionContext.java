package io.github.blakedunaway.billing.model;

import io.github.blakedunaway.authserver.business.model.user.PlatformUserTier;
import lombok.Getter;
import lombok.experimental.Accessors;

@Getter
@Accessors(fluent = true)
public final class StripeSubscriptionContext extends StripeEventContext {


    public StripeSubscriptionContext(final StripeEventMetaData receivedMetadata,
                                     final PlatformUserTierState currentPlatformUser,
                                     final PlatformUserTier targetTier) {
        super(receivedMetadata, currentPlatformUser, targetTier);
    }

}

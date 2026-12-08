package io.github.blakedunaway.authserver.integration.repository.gateway;

import io.github.blakedunaway.authserver.business.model.user.PlatformUserTier;

import java.util.List;
import java.util.UUID;

public interface PlatformUserTierRepository {

    List<PlatformUserTier> findAll();

    List<PlatformUserTier> findAllForUpdate();

    void clearBaseTier();

    PlatformUserTier findById(final UUID id);

    PlatformUserTier findByStripePriceId(final String stripePriceId);

    PlatformUserTier findByPrice(int price);

    boolean updateStripeReferences(UUID tierId, String stripePriceId, String stripeProductId);

    PlatformUserTier save(PlatformUserTier tier);


}

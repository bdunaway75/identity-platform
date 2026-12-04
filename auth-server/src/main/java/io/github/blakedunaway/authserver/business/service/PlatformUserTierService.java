package io.github.blakedunaway.authserver.business.service;

import io.github.blakedunaway.authserver.business.model.user.PlatformUserTier;
import io.github.blakedunaway.authserver.integration.repository.gateway.PlatformUserTierRepository;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;

import java.util.List;
import java.util.Comparator;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PlatformUserTierService {

    private final PlatformUserTierRepository platformUserTierRepository;

    public List<PlatformUserTier> findAllTiers() {
        return platformUserTierRepository.findAll();
    }

    public PlatformUserTier findTierById(final UUID tierId) {
        return platformUserTierRepository.findById(tierId);
    }

    public PlatformUserTier saveTier(final PlatformUserTier tier) {
        return platformUserTierRepository.save(tier);
    }

    public PlatformUserTier resolvePlatformUserTier(final String stripePriceId) {
        return StringUtils.isBlank(stripePriceId) ? null : platformUserTierRepository.findByStripePriceId(stripePriceId);
    }

    public void updateStripeReferences(final UUID tierId, final String stripePriceId, final String stripeProductId) {
        Assert.notNull(tierId, "Tier ID is required");
        Assert.hasText(stripePriceId, "Stripe price ID is required");
        Assert.hasText(stripeProductId, "Stripe product ID is required");
        if (!platformUserTierRepository.updateStripeReferences(tierId, stripePriceId, stripeProductId)) {
            throw new IllegalStateException("Platform user tier not found: " + tierId);
        }
    }

    public PlatformUserTier resolveStarterTier() {
        return findAllTiers().stream()
                             .filter(Objects::nonNull)
                             .min(Comparator.comparingInt(PlatformUserTier::getTierOrder))
                             .orElseThrow(() -> new IllegalStateException("No tier found to downgrade to"));
    }

}

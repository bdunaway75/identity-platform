package io.github.blakedunaway.authserver.integration.repository.gateway;



import io.github.blakedunaway.authserver.business.model.user.PlatformUser;

import java.util.Optional;
import java.time.Instant;
import java.util.UUID;

public interface PlatformUserRepository {

    PlatformUser save(final PlatformUser platformUser);

    Optional<PlatformUser> findByEmailIgnoreCase(final String email);

    int getTotalUserCount(final String email);

    int getTotalClientCount(final String email);

    PlatformUser loadPlatformUserById(final UUID uuid);

    Instant findSubscriptionSyncedAt(UUID userId);

    boolean updateTier(final UUID userId, final UUID tierId);

    boolean markSubscriptionSynchronized(UUID userId, Instant syncedAt);

}

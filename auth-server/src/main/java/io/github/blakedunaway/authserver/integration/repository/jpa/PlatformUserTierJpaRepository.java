package io.github.blakedunaway.authserver.integration.repository.jpa;

import io.github.blakedunaway.authserver.integration.entity.PlatformUserTierEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.List;
import java.util.UUID;

@Repository
public interface PlatformUserTierJpaRepository extends JpaRepository<PlatformUserTierEntity, UUID> {

    Optional<PlatformUserTierEntity> findByTierNameIgnoreCase(final String tierName);

    Optional<PlatformUserTierEntity> findByStripPriceId(final String stripPriceId);

    Optional<PlatformUserTierEntity> findByTierPrice(int price);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select tier from PlatformUserTierEntity tier")
    List<PlatformUserTierEntity> findAllForUpdate();

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update PlatformUserTierEntity tier set tier.baseTier = false where tier.baseTier = true")
    int clearBaseTier();

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update PlatformUserTierEntity tier set tier.stripPriceId = :priceId, tier.stripeProductId = :productId where tier.tierId = :tierId")
    int updateStripeReferences(@Param("tierId") UUID tierId, @Param("priceId") String priceId, @Param("productId") String productId);


}

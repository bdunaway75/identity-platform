package io.github.blakedunaway.authserver.integration.repository.jpa;

import io.github.blakedunaway.authserver.integration.entity.PlatformUserTierEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface PlatformUserTierJpaRepository extends JpaRepository<PlatformUserTierEntity, UUID> {

    Optional<PlatformUserTierEntity> findByTierNameIgnoreCase(final String tierName);

    Optional<PlatformUserTierEntity> findByStripPriceId(final String stripPriceId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update PlatformUserTierEntity tier set tier.stripPriceId = :priceId where tier.tierId = :tierId")
    int updateStripePriceId(@Param("tierId") UUID tierId, @Param("priceId") String priceId);

}

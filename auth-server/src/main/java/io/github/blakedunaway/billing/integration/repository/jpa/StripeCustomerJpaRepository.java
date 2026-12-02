package io.github.blakedunaway.billing.integration.repository.jpa;

import io.github.blakedunaway.billing.integration.entity.StripeCustomerEntity;
import io.github.blakedunaway.billing.model.PlatformUserTierState;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface StripeCustomerJpaRepository extends JpaRepository<StripeCustomerEntity, UUID> {

    @Query("""
            select platformUser.userId, tier.tierOrder
            from PlatformUserEntity platformUser
            join StripeCustomerEntity customer on customer.platformUserId = platformUser.userId
            left join platformUser.tier tier
            where customer.stripeCustomerId = :stripeCustomerId
            """)
    Optional<PlatformUserTierState> findTierStateByStripeCustomerId(@Param("stripeCustomerId") String stripeCustomerId);

}

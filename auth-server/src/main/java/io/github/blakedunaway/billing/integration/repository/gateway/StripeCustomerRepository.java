package io.github.blakedunaway.billing.integration.repository.gateway;

import io.github.blakedunaway.billing.model.StripeCustomer;
import io.github.blakedunaway.billing.model.PlatformUserTierState;

import java.util.UUID;

public interface StripeCustomerRepository {

    StripeCustomer save(StripeCustomer customer);

    StripeCustomer findByPlatformUserId(UUID platformUserId);

    PlatformUserTierState findTierStateByStripeCustomerId(String stripeCustomerId);

}

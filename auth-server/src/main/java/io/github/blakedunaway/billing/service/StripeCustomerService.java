package io.github.blakedunaway.billing.service;

import io.github.blakedunaway.billing.model.StripeCustomer;
import io.github.blakedunaway.billing.model.PlatformUserTierState;
import io.github.blakedunaway.billing.integration.repository.gateway.StripeCustomerRepository;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class StripeCustomerService {

    private final StripeCustomerRepository stripeCustomerRepository;

    public StripeCustomer save(final StripeCustomer customer) {
        return stripeCustomerRepository.save(customer);
    }

    public StripeCustomer findByPlatformUserId(final UUID platformUserId) {
        return stripeCustomerRepository.findByPlatformUserId(platformUserId);
    }

    public PlatformUserTierState findTierStateByStripeCustomerId(final String stripeCustomerId) {
        return StringUtils.isBlank(stripeCustomerId) ? null : stripeCustomerRepository.findTierStateByStripeCustomerId(stripeCustomerId);
    }

}

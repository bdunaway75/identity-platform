package io.github.blakedunaway.billing.integration.repository.implementation;

import io.github.blakedunaway.billing.model.StripeCustomer;
import io.github.blakedunaway.billing.model.PlatformUserTierState;
import io.github.blakedunaway.billing.integration.repository.gateway.StripeCustomerRepository;
import io.github.blakedunaway.billing.integration.repository.jpa.StripeCustomerJpaRepository;
import io.github.blakedunaway.billing.mapper.StripeCustomerMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

import java.util.UUID;

@Repository
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StripeCustomerRepositoryImpl implements StripeCustomerRepository {

    private final StripeCustomerJpaRepository stripeCustomerJpaRepository;

    private final StripeCustomerMapper stripeCustomerMapper;

    @Override
    @Transactional
    public StripeCustomer save(final StripeCustomer customer) {
        Assert.notNull(customer, "Stripe customer cannot be null");
        Assert.notNull(customer.getPlatformUserId(), "Platform user ID cannot be null");
        Assert.hasText(customer.getStripeCustomerId(), "Stripe customer ID cannot be blank");

        return stripeCustomerMapper.stripeCustomerEntityToStripeCustomer(
                stripeCustomerJpaRepository.saveAndFlush(stripeCustomerMapper.stripeCustomerToStripeCustomerEntity(customer)));
    }

    @Override
    public StripeCustomer findByPlatformUserId(final UUID platformUserId) {
        return stripeCustomerJpaRepository.findById(platformUserId)
                                          .map(stripeCustomerMapper::stripeCustomerEntityToStripeCustomer)
                                          .orElse(null);
    }

    @Override
    public PlatformUserTierState findTierStateByStripeCustomerId(final String stripeCustomerId) {
        return stripeCustomerJpaRepository.findTierStateByStripeCustomerId(stripeCustomerId)
                                          .orElse(null);
    }

}

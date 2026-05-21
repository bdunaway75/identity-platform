package io.github.blakedunaway.billing.mapper;

import io.github.blakedunaway.billing.model.StripeCustomer;
import io.github.blakedunaway.billing.integration.entity.StripeCustomerEntity;
import org.mapstruct.Mapper;

@Mapper
public abstract class StripeCustomerMapper {

    public StripeCustomer stripeCustomerEntityToStripeCustomer(final StripeCustomerEntity entity) {
        if (entity == null) {
            return null;
        }
        return StripeCustomer.builder()
                             .platformUserId(entity.getPlatformUserId())
                             .stripeCustomerId(entity.getStripeCustomerId())
                             .build();
    }

    public StripeCustomerEntity stripeCustomerToStripeCustomerEntity(final StripeCustomer customer) {
        if (customer == null) {
            return null;
        }
        return new StripeCustomerEntity(customer.getPlatformUserId(), customer.getStripeCustomerId());
    }

}

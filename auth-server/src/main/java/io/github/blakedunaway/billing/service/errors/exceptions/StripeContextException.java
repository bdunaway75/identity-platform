package io.github.blakedunaway.billing.service.errors.exceptions;

import lombok.Getter;

@Getter
public class StripeContextException extends StripeRuntimeException {

    public StripeContextException(final String customerId, final String targetPriceId) {
        super("Unable to prepare Stripe context for customer " + customerId + " and target price " + targetPriceId);
    }
}

package io.github.blakedunaway.billing.service.errors.exceptions;

import io.github.blakedunaway.billing.model.StripeEventContext;

public class StripeUserNotFoundException extends StripeRuntimeException {

    public StripeUserNotFoundException() {
        this(null);
    }

    public StripeUserNotFoundException(final StripeEventContext context) {
        super("Unable to find Stripe User", context);
    }

}

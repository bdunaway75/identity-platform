package io.github.blakedunaway.billing.service.errors.exceptions;

import io.github.blakedunaway.billing.model.StripeEventContext;

public class StripeTierNotFoundException extends StripeRuntimeException {

    public StripeTierNotFoundException() {
        this(null);
    }

    public StripeTierNotFoundException(final StripeEventContext context) {
        super("Unable to find Stripe Tier", context);
    }

}

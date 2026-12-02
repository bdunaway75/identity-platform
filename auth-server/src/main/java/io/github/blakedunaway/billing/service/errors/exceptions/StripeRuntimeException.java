package io.github.blakedunaway.billing.service.errors.exceptions;

import io.github.blakedunaway.billing.model.StripeEventContext;
import lombok.Getter;

public class StripeRuntimeException extends RuntimeException {

    @Getter
    private final StripeEventContext context;

    public StripeRuntimeException(final String message) {
        this(message, null);
    }

    public StripeRuntimeException(final String message, final StripeEventContext context) {
        super(message);
        this.context = context;
    }
}

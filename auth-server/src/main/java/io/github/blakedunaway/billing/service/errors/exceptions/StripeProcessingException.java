package io.github.blakedunaway.billing.service.errors.exceptions;

import io.github.blakedunaway.billing.model.StripeEventMetaData;

public class StripeProcessingException extends StripeRuntimeException {

    public StripeProcessingException(final StripeEventMetaData metaData) {
        super("Exception while processing event with id of " + metaData.getEventId());
    }

    public StripeProcessingException(final StripeEventMetaData metaData, final Throwable cause) {
        this(metaData);
        initCause(cause);
    }

}

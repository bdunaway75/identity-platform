package io.github.blakedunaway.billing.service.errors.handler;

import com.stripe.exception.StripeException;
import io.github.blakedunaway.billing.model.StripeEventMetaData;
import io.github.blakedunaway.billing.service.StripeEventService;
import io.github.blakedunaway.billing.service.errors.exceptions.StripeRuntimeException;
import io.github.blakedunaway.billing.service.errors.exceptions.StripeProcessingException;
import org.springframework.beans.factory.annotation.Autowired;

public abstract class StripeErrorHandler {

    @Autowired
    protected StripeEventService stripeEventService;

    public abstract boolean supports(StripeRuntimeException e);

    public void handle(final Exception e, final StripeEventMetaData metaData) {
        try {
            if (e instanceof StripeRuntimeException failure) {
                handle(failure);
            }
        } catch (StripeException recoveryFailure) {
            throw new StripeProcessingException(metaData, recoveryFailure);
        }
    }

    protected abstract void handle(final StripeRuntimeException failure) throws StripeException;

}

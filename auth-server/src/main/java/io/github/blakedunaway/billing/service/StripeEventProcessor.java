package io.github.blakedunaway.billing.service;

import io.github.blakedunaway.billing.model.StripeEventContext;
import io.github.blakedunaway.authserver.business.service.UserService;
import io.github.blakedunaway.billing.model.StripeEventMetaData;
import io.github.blakedunaway.billing.service.errors.exceptions.StripeEventCompletionException;
import io.github.blakedunaway.billing.service.errors.exceptions.StripeProcessingException;
import io.github.blakedunaway.billing.service.errors.exceptions.StripeRuntimeException;
import io.github.blakedunaway.billing.service.handler.StripeEventHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class StripeEventProcessor {

    private final StripeEventService stripeEventService;

    private final UserService userService;

    // The user change and successful completion commit as one unit before returning.
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public <C extends StripeEventContext> C processAndComplete(final StripeEventHandler<C> handler, final StripeEventMetaData metaData) {

        try {
            C context = null;
            if (handler.shouldProcess(metaData)) {
                context = handler.prepareContext(metaData);
                if (!context.noop()) {
                    handler.process(context);
                }
                userService.markSubscriptionSynchronized(context.currentPlatformUser().id());
            }
            if (!stripeEventService.markProcessed(metaData.getEventId())) {
                throw new StripeEventCompletionException();
            }
            if (context != null) {
                stripeEventService.markSynchronizedEvents(metaData.getEventId(), handler.supportedEventTypes());
            }
            return context;
        } catch (final StripeRuntimeException e) {
            throw e;
        } catch (final Exception e) {
            throw new StripeProcessingException(metaData, e);
        }
    }

}

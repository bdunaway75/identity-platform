package io.github.blakedunaway.billing.service.handler;

import io.github.blakedunaway.authserver.business.service.UserService;
import io.github.blakedunaway.billing.model.StripeEventContext;
import io.github.blakedunaway.billing.model.StripeEventMetaData;
import io.github.blakedunaway.billing.model.enums.StripeSupportedEventTypes;
import io.github.blakedunaway.billing.service.StripeEventClaimManager;
import io.github.blakedunaway.billing.service.StripeEventProcessor;
import io.github.blakedunaway.billing.service.StripeEventService;
import io.github.blakedunaway.billing.service.errors.handler.StripeErrorHandler;
import io.github.blakedunaway.billing.service.errors.handler.StripeErrorHandlerDispatcher;
import io.github.blakedunaway.billing.validation.StripeEventContextValidator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;

import java.util.Arrays;
import java.util.List;

@Slf4j
public abstract class StripeEventHandler<C extends StripeEventContext> {

    @Autowired
    protected StripeErrorHandlerDispatcher dispatcher;

    @Autowired
    protected UserService userService;

    @Autowired
    private StripeEventContextValidator stripeEventContextValidator;

    @Autowired
    private StripeEventProcessor stripeEventProcessor;

    @Autowired
    private StripeEventService stripeEventService;

    @Autowired
    private StripeEventClaimManager claimManager;

    //at this point, assume the event has been saved, and we can replay the processing of events if an error occurs
    @Async
    public void handle(final StripeEventMetaData metaData) {
        if (claimManager.lockCustomer(metaData.getCustomerId())) {
            try {
                if (stripeEventService.findById(metaData.getEventId()).isProcessed()) {
                    return;
                }
                stripeEventProcessor.processAndComplete(this, metaData);
            } catch (final Exception failure) {
                log.error("Unable to process Stripe event {}.", metaData.getEventId(), failure);
                final StripeErrorHandler errorHandler = dispatcher.dispatch(failure);
                if (errorHandler != null) {
                    errorHandler.handle(failure, metaData);
                }
            } finally {
                claimManager.unlockCustomer(metaData.getCustomerId());
            }
        }
    }

    public abstract C prepareContext(final StripeEventMetaData metaData);

    public void validate(final StripeEventContext context) {
        this.stripeEventContextValidator.validate(context);
    }

    public boolean shouldProcess(final StripeEventMetaData metaData) {
        return true;
    }

    public void process(final C context) {
        userService.updatePlatformUserTier(context.currentPlatformUser().id(), context.targetTier().getId());
    }

    public abstract boolean supportsEventType(String eventType);

    public List<String> supportedEventTypes() {
        return Arrays.stream(StripeSupportedEventTypes.values()).flatMap(type -> type.getEventNames().stream())
                     .filter(this::supportsEventType).toList();
    }

}

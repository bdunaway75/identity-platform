package io.github.blakedunaway.billing.service;

import io.github.blakedunaway.billing.model.StripeEvent;
import io.github.blakedunaway.billing.model.StripeEventMetaData;
import io.github.blakedunaway.billing.service.handler.StripeEventHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class StripeEventReplayJob {

    private final StripeEventService stripeEventService;

    private final List<StripeEventHandler<?>> eventHandlers;

    @Scheduled(cron = "${stripe.event-replay.cron:0 * * * * *}")
    public void replay() {
        final List<String> eventTypes = eventHandlers.stream()
                                                     .flatMap(handler -> handler.supportedEventTypes().stream())
                                                     .distinct().toList();
        if (eventTypes.isEmpty()) {
            return;
        }
        final List<StripeEvent> events = stripeEventService.findPendingForReplay(eventTypes);
        log.info("Stripe event replay found {} pending events.", events.size());
        int submitted = 0;
        for (final StripeEvent event : events) {
            try {
                final StripeEventHandler<?> handler = eventHandlers.stream()
                        .filter(candidate -> candidate.supportsEventType(event.getEventType())).findFirst().orElseThrow();
                handler.handle(StripeEventMetaData.from(event));
                submitted++;
                log.debug("Submitted Stripe event {} for customer {} for replay.", event.getEventId(), event.getCustomerId());
            } catch (final Exception failure) {
                log.error("Unable to replay Stripe event {} for customer {}.", event.getEventId(), event.getCustomerId(), failure);
            }
        }
        if (!events.isEmpty()) {
            log.info("Stripe event replay submitted {} events; {} submissions failed.", submitted, events.size() - submitted);
        }
    }
}

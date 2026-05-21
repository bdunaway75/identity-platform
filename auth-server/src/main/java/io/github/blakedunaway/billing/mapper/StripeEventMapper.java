package io.github.blakedunaway.billing.mapper;

import io.github.blakedunaway.billing.model.StripeEvent;
import io.github.blakedunaway.billing.integration.entity.StripeEventEntity;
import org.mapstruct.Mapper;

@Mapper
public abstract class StripeEventMapper {

    public StripeEvent stripeEventEntityToStripeEvent(final StripeEventEntity entity) {
        if (entity == null) {
            return null;
        }

        return StripeEvent.builder()
                          .eventId(entity.getEventId())
                          .eventType(entity.getEventType())
                          .customerId(entity.getCustomerId())
                          .payload(entity.getPayload())
                          .processed(entity.isProcessed())
                          .receivedAt(entity.getReceivedAt())
                          .processedAt(entity.getProcessedAt())
                          .build();
    }

    public StripeEventEntity stripeEventToStripeEventEntity(final StripeEvent stripeEvent) {
        if (stripeEvent == null) {
            return null;
        }

        return new StripeEventEntity(stripeEvent.getEventId(),
                                     stripeEvent.getEventType(),
                                     stripeEvent.getCustomerId(),
                                     stripeEvent.getPayload(),
                                     stripeEvent.isProcessed(),
                                     stripeEvent.getReceivedAt(),
                                     stripeEvent.getProcessedAt());
    }

}

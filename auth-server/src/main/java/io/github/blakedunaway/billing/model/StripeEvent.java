package io.github.blakedunaway.billing.model;

import com.stripe.model.Event;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;

@Getter
@Builder(toBuilder = true)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class StripeEvent {

    private final String eventId;

    private final String eventType;

    private final String customerId;

    private final String payload;

    @Builder.Default
    private final boolean processed = false;

    private final Instant receivedAt;

    private final Instant processedAt;

    public static StripeEvent of(final Event event, final String payload) {
        return StripeEvent.builder().eventId(event.getId()).eventType(event.getType())
                          .customerId(StripeEventMetaData.resolveCustomerId(event)).payload(payload)
                          .receivedAt(Instant.now()).build();
    }

}

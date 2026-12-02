package io.github.blakedunaway.billing.integration.entity;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "stripe_event")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StripeEventEntity {

    @Id
    @Column(name = "event_id", nullable = false, updatable = false)
    private String eventId;

    @Column(name = "event_type", nullable = false)
    private String eventType;

    @Column(name = "customer_id")
    private String customerId;

    @Column(name = "payload", length = Integer.MAX_VALUE)
    private String payload;

    @Column(name = "processed")
    private boolean processed;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column(name = "processed_at")
    private Instant processedAt;

    public StripeEventEntity(final String eventId,
                             final String eventType,
                             final String customerId,
                             final String payload,
                             final boolean processed,
                             final Instant receivedAt,
                             final Instant processedAt) {
        this.eventId = eventId;
        this.eventType = eventType;
        this.customerId = customerId;
        this.payload = payload;
        this.processed = processed;
        this.receivedAt = receivedAt;
        this.processedAt = processedAt;
    }

}

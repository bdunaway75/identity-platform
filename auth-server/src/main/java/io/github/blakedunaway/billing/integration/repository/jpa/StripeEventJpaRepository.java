package io.github.blakedunaway.billing.integration.repository.jpa;

import io.github.blakedunaway.billing.integration.entity.StripeEventEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface StripeEventJpaRepository extends JpaRepository<StripeEventEntity, String> {

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE StripeEventEntity event
            SET event.processed = true, event.processedAt = CURRENT_TIMESTAMP
            WHERE event.eventId = :eventId
            """)
    int markProcessed(@Param("eventId") String eventId);

    @Query("""
            SELECT event FROM StripeEventEntity event
            WHERE event.processed = false AND event.customerId IS NOT NULL
              AND event.payload IS NOT NULL AND event.eventType IN :eventTypes
              AND NOT EXISTS (
                  SELECT newer.eventId FROM StripeEventEntity newer
                  WHERE newer.processed = false AND newer.customerId = event.customerId
                    AND newer.payload IS NOT NULL AND newer.eventType IN :eventTypes
                    AND (newer.receivedAt > event.receivedAt
                         OR (newer.receivedAt = event.receivedAt AND newer.eventId > event.eventId))
              )
            """)
    List<StripeEventEntity> findPendingForReplay(@Param("eventTypes") Collection<String> eventTypes);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE StripeEventEntity event
            SET event.processed = true, event.processedAt = CURRENT_TIMESTAMP
            WHERE event.processed = false AND event.eventType IN :eventTypes
              AND event.customerId = (SELECT receipt.customerId FROM StripeEventEntity receipt WHERE receipt.eventId = :eventId)
              AND event.receivedAt <= (SELECT receipt.receivedAt FROM StripeEventEntity receipt WHERE receipt.eventId = :eventId)
            """)
    int markSynchronizedEvents(@Param("eventId") String eventId, @Param("eventTypes") Collection<String> eventTypes);

}

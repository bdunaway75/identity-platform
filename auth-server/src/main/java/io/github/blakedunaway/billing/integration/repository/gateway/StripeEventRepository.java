package io.github.blakedunaway.billing.integration.repository.gateway;

import io.github.blakedunaway.billing.model.StripeEvent;

import java.util.Collection;
import java.util.List;

public interface StripeEventRepository {

    StripeEvent save(final StripeEvent stripeEvent);

    StripeEvent findById(final String eventId);

    boolean existsById(final String eventId);

    void insert(StripeEvent stripeEvent);

    boolean markProcessed(String eventId);

    List<StripeEvent> findPendingForReplay(Collection<String> eventTypes);

    void markSynchronizedEvents(String eventId, Collection<String> eventTypes);

}

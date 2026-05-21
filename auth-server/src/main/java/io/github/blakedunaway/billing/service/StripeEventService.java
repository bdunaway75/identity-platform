package io.github.blakedunaway.billing.service;

import io.github.blakedunaway.billing.model.StripeEvent;
import io.github.blakedunaway.billing.integration.repository.gateway.StripeEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;

@Service
@RequiredArgsConstructor
public class StripeEventService {

    private final StripeEventRepository stripeEventRepository;

    public StripeEvent save(final StripeEvent stripeEvent) {
        return stripeEventRepository.save(stripeEvent);
    }

    public StripeEvent findById(final String eventId) {
        return stripeEventRepository.findById(eventId);
    }

    public boolean markProcessed(final String eventId) {
        return stripeEventRepository.markProcessed(eventId);
    }

    public List<StripeEvent> findPendingForReplay(final Collection<String> eventTypes) {
        return stripeEventRepository.findPendingForReplay(eventTypes);
    }

    public void markSynchronizedEvents(final String eventId, final Collection<String> eventTypes) {
        stripeEventRepository.markSynchronizedEvents(eventId, eventTypes);
    }

    public void saveIfAbsent(final StripeEvent event) {
        try {
            stripeEventRepository.insert(event);
        } catch (DataIntegrityViolationException duplicate) {
            if (!stripeEventRepository.existsById(event.getEventId())) {
                throw duplicate;
            }
        }
    }

}

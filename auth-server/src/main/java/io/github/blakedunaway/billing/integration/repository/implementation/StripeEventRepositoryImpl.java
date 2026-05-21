package io.github.blakedunaway.billing.integration.repository.implementation;

import io.github.blakedunaway.billing.model.StripeEvent;
import io.github.blakedunaway.billing.integration.repository.gateway.StripeEventRepository;
import io.github.blakedunaway.billing.integration.repository.jpa.StripeEventJpaRepository;
import io.github.blakedunaway.billing.mapper.StripeEventMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.util.Assert;

import java.util.Collection;
import java.util.List;

@Repository
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StripeEventRepositoryImpl implements StripeEventRepository {

    private final StripeEventJpaRepository stripeEventJpaRepository;

    private final StripeEventMapper stripeEventMapper;

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    @Transactional
    public StripeEvent save(final StripeEvent stripeEvent) {
        Assert.notNull(stripeEvent, "Stripe event cannot be null");
        Assert.hasText(stripeEvent.getEventId(), "Stripe event ID cannot be blank");
        Assert.hasText(stripeEvent.getEventType(), "Stripe event type cannot be blank");
        Assert.notNull(stripeEvent.getReceivedAt(), "Stripe event received time cannot be null");

        return stripeEventMapper.stripeEventEntityToStripeEvent(
                stripeEventJpaRepository.saveAndFlush(stripeEventMapper.stripeEventToStripeEventEntity(stripeEvent)));
    }

    @Override
    public StripeEvent findById(final String eventId) {
        return stripeEventJpaRepository.findById(eventId)
                                       .map(stripeEventMapper::stripeEventEntityToStripeEvent)
                                       .orElse(null);
    }

    @Override
    public boolean existsById(final String eventId) {
        return stripeEventJpaRepository.existsById(eventId);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void insert(final StripeEvent stripeEvent) {
        entityManager.persist(stripeEventMapper.stripeEventToStripeEventEntity(stripeEvent));
        entityManager.flush();
    }

    @Override
    @Transactional
    public boolean markProcessed(final String eventId) {
        return stripeEventJpaRepository.markProcessed(eventId) == 1;
    }

    @Override
    public List<StripeEvent> findPendingForReplay(final Collection<String> eventTypes) {
        return stripeEventJpaRepository.findPendingForReplay(eventTypes).stream()
                                       .map(stripeEventMapper::stripeEventEntityToStripeEvent).toList();
    }

    @Override
    @Transactional
    public void markSynchronizedEvents(final String eventId, final Collection<String> eventTypes) {
        stripeEventJpaRepository.markSynchronizedEvents(eventId, eventTypes);
    }

}

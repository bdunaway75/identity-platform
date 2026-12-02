package io.github.blakedunaway.billing.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.locks.ReentrantLock;

@Service
public class StripeEventClaimManager {

    private final ConcurrentMap<String, ReentrantLock> locks = new ConcurrentHashMap<>();

    public boolean lockCustomer(final String customerId) {
        final ReentrantLock customerLock = locks.computeIfAbsent(customerId, id -> new ReentrantLock());
        return customerLock.tryLock();
    }

    public void awaitCustomerLock(final String customerId) {
        locks.computeIfAbsent(customerId, id -> new ReentrantLock()).lock();
    }

    public void unlockCustomer(final String customerId) {
        final ReentrantLock customerLock = locks.get(customerId);
        if (customerLock != null) {
            customerLock.unlock();
        }
    }

}

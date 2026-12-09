package io.github.blakedunaway.billing.service;


import com.stripe.StripeClient;
import com.stripe.exception.InvalidRequestException;
import com.stripe.exception.StripeException;
import com.stripe.model.Customer;
import com.stripe.model.InvoicePayment;
import com.stripe.model.Price;
import com.stripe.model.Refund;
import com.stripe.model.Subscription;
import com.stripe.model.SubscriptionItem;
import com.stripe.model.billingportal.Session;
import com.stripe.net.RequestOptions;
import com.stripe.param.CustomerCreateParams;
import com.stripe.param.InvoicePaymentListParams;
import com.stripe.param.PriceListParams;
import com.stripe.param.RefundCreateParams;
import com.stripe.param.RefundListParams;
import com.stripe.param.SubscriptionCreateParams;
import com.stripe.param.SubscriptionListParams;
import com.stripe.param.billingportal.SessionCreateParams;
import com.stripe.param.billingportal.SessionCreateParams.FlowData;
import com.stripe.param.billingportal.SessionCreateParams.FlowData.AfterCompletion;
import com.stripe.param.billingportal.SessionCreateParams.FlowData.AfterCompletion.Redirect;
import com.stripe.param.billingportal.SessionCreateParams.FlowData.SubscriptionUpdateConfirm;
import io.github.blakedunaway.authserver.business.model.user.PlatformUser;
import io.github.blakedunaway.authserver.business.model.user.PlatformUserTier;
import io.github.blakedunaway.authserver.business.service.PlatformUserTierService;
import io.github.blakedunaway.authserver.business.service.UserService;
import io.github.blakedunaway.billing.model.PlatformUserTierState;
import io.github.blakedunaway.billing.model.StripeCustomer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.ListUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.web.util.UriComponentsBuilder;

import jakarta.ws.rs.InternalServerErrorException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class StripeService {

    private final StripeClient stripeClient;

    private final StripeCustomerService stripeCustomerService;

    private final PlatformUserTierService platformUserTierService;

    private final UserService userService;

    private final StripeEventClaimManager claimManager;

    @Value("${stripe.subscription-sync-interval-ms:60000}")
    private long subscriptionSyncIntervalMillis;

    @Value("${auth-server.frontend.origin}")
    private String frontendOrigin;

    @Value("${auth-server.issuer}")
    private String authServerOrigin;


    public ResponseEntity<String> handlePortalReturn(final String subscriptionId) {
        try {
            final Subscription subscription = retrieveSubscription(subscriptionId);
            final String customerId = subscription.getCustomer();
            if (!claimManager.lockCustomer(customerId)) {
                return redirectToFrontend("/subscriptions", "You account is currently processing updates, check back in a few!");
            }
            try {
                synchronizeSubscription(customerId);
                return redirectToFrontend("/subscriptions/success", null);
            } finally {
                claimManager.unlockCustomer(customerId);
            }
        } catch (final Exception failure) {
            log.error("Unable to synchronize subscription after portal return for {}.", subscriptionId, failure);
            return redirectToFrontend("/subscriptions", "We're experiencing some technical difficulties, please check back later!");
        }
    }

    private ResponseEntity<String> redirectToFrontend(final String path, final String message) {
        final UriComponentsBuilder redirect = UriComponentsBuilder.fromUriString(frontendOrigin + path);
        if (message != null) {
            redirect.queryParam("message", message);
        }
        return ResponseEntity.status(HttpStatus.SEE_OTHER).location(redirect.build().encode().toUri()).build();
    }

    public PlatformUserTier synchronizeSubscription(final String customerId) throws StripeException {
        final List<Subscription> subscriptions = findActiveSubscriptionsByCustomerId(customerId);
        final PlatformUserTierState user = stripeCustomerService.findTierStateByStripeCustomerId(customerId);
        final PlatformUserTier targetTier = subscriptions.isEmpty()
                                            ? platformUserTierService.resolveStarterTier()
                                            : resolvePlatformUserTier(getPriceIdFromSubscription(subscriptions.getFirst()));
        Assert.notNull(user, "Stripe customer has no platform user");
        Assert.notNull(targetTier, "Stripe subscription has no matching tier");
        if (subscriptions.size() > 1) {
            processDuplicateSubscriptions(subscriptions.subList(1, subscriptions.size()));
        }
        if (!user.isOnTier(targetTier)) {
            // The repository save commits before returning, while the customer lock is still held.
            userService.updatePlatformUserTier(user.id(), targetTier.getId());
        }
        userService.markSubscriptionSynchronized(user.id());
        return targetTier;
    }

    public PlatformUserTier resolvePlatformUserTier(final String priceId) throws StripeException {
        final PlatformUserTier tier = platformUserTierService.resolvePlatformUserTier(priceId);
        if (tier != null || StringUtils.isBlank(priceId)) {
            return tier;
        }
        final Price price = stripeClient.v1().prices().retrieve(priceId);
        final String tierId = price.getMetadata().get("platformUserTierId");
        return tierId == null ? null : platformUserTierService.findTierById(UUID.fromString(tierId));
    }

    public PlatformUser synchronizeSubscriptionIfStale(final PlatformUser user) {
        if (user.isDemoUser() || !subscriptionSyncRequired(user)) {
            return user;
        }
        final StripeCustomer customer = stripeCustomerService.findByPlatformUserId(user.getId());
        if (customer == null) {
            return user;
        }
        final boolean waitedForLock = !claimManager.lockCustomer(customer.getStripeCustomerId());
        if (waitedForLock) {
            claimManager.awaitCustomerLock(customer.getStripeCustomerId());
        }
        try { //waited for lock, so user underwent resyncing during that wait; we do not need to resync again but grab the fresh user
            if (waitedForLock) {
                return userService.loadPlatformUserById(user.getId());
            }
            final Instant subscriptionSyncedAt = userService.findSubscriptionSyncedAt(user.getId());
            if (subscriptionSyncedAt != null && subscriptionSyncedAt.isAfter(Instant.now().minusMillis(subscriptionSyncIntervalMillis))) {
                return userService.loadPlatformUserById(user.getId());
            }
            final Instant syncedAt = Instant.now();
            log.info("Synchronizing stale subscription state for customer {}.", customer.getStripeCustomerId());
            final PlatformUserTier targetTier = synchronizeSubscription(customer.getStripeCustomerId());
            log.info("Synchronized subscription state for customer {} to tier {}.", customer.getStripeCustomerId(), targetTier.getName());
            return PlatformUser.from(user).tier(targetTier).subscriptionSyncedAt(syncedAt).build();
        } catch (final StripeException failure) {
            log.warn("Unable to synchronize subscription for customer {}; retaining the last known tier.",
                     customer.getStripeCustomerId(), failure);
            return user;
        } finally {
            claimManager.unlockCustomer(customer.getStripeCustomerId());
        }
    }

    private boolean subscriptionSyncRequired(final PlatformUser user) {
        return user.getSubscriptionSyncedAt() == null ||
               !user.getSubscriptionSyncedAt().isAfter(Instant.now().minusMillis(subscriptionSyncIntervalMillis));
    }

    public List<Subscription> findActiveSubscriptionsByCustomerId(final String customerId) throws StripeException {
        return findSubscriptionsByCustomerId(customerId, SubscriptionListParams.Status.ACTIVE);
    }

    public boolean hasActiveSubscriptionsForTier(final PlatformUserTier tier) throws StripeException {
        String productId = tier.getStripeProductId();
        if (StringUtils.isBlank(productId)) {
            if (StringUtils.isBlank(tier.getStripePriceId())) {
                return false;
            }
            productId = stripeClient.v1().prices().retrieve(tier.getStripePriceId()).getProduct();
        }
        final PriceListParams prices = PriceListParams.builder().setProduct(productId).setLimit(100L).build();
        for (final Price price : stripeClient.v1().prices().list(prices).autoPagingIterable()) {
            final SubscriptionListParams subscriptions = SubscriptionListParams.builder().setPrice(price.getId())
                                                                               .setStatus(SubscriptionListParams.Status.ACTIVE).setLimit(1L).build();
            if (!stripeClient.v1().subscriptions().list(subscriptions).getData().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private List<Subscription> findSubscriptionsByCustomerId(final String customerId,
                                                             final SubscriptionListParams.Status status) throws StripeException {
        Assert.hasText(customerId, "Stripe customer ID cannot be blank");
        final SubscriptionListParams params = SubscriptionListParams.builder()
                                                                    .setCustomer(customerId)
                                                                    .setStatus(status)
                                                                    .setLimit(100L)
                                                                    .build();

        final List<Subscription> subscriptions = new ArrayList<>();
        for (final Subscription subscription : stripeClient.v1().subscriptions().list(params).autoPagingIterable()) {
            subscriptions.add(subscription);
        }
        subscriptions.sort(Comparator.comparing(Subscription::getCreated).reversed()
                                     .thenComparing(Subscription::getId));
        return subscriptions;
    }

    private Customer getOrCreateCustomer(final PlatformUser user) throws StripeException {
        final StripeCustomer existing = stripeCustomerService.findByPlatformUserId(user.getId());

        if (existing != null) {
            try {
                final Customer customer = stripeClient.v1().customers().retrieve(existing.getStripeCustomerId());
                if (!Boolean.TRUE.equals(customer.getDeleted())) {
                    return customer;
                }
            } catch (final InvalidRequestException failure) {
                if (!"resource_missing".equals(failure.getCode())) { //resource_missing indicates the customer doesnt exist on stripe
                    throw failure;
                }
            }
            log.info("Replacing missing Stripe customer {} for platform user {}.", existing.getStripeCustomerId(), user.getId());
        }
        final CustomerCreateParams params = CustomerCreateParams.builder().setEmail(user.getEmail()).build();
        final RequestOptions options = RequestOptions.builder()
                                                     .setIdempotencyKey("stripe-customer-" + user.getId()
                                                                        + (existing == null ? "" : "-replace-" + existing.getStripeCustomerId()))
                                                     .build();
        final Customer customer = stripeClient.v1().customers().create(params, options);
        stripeCustomerService.save(StripeCustomer.builder()
                                                 .platformUserId(user.getId())
                                                 .stripeCustomerId(customer.getId())
                                                 .build());
        return customer;
    }

    public Subscription retrieveSubscription(final String subscriptionId) throws StripeException {
        Assert.hasText(subscriptionId, "Stripe subscription ID cannot be blank");
        return stripeClient.v1().subscriptions().retrieve(subscriptionId);
    }

    public void cancelSubscription(final String subscriptionId) throws StripeException {
        Assert.hasText(subscriptionId, "Stripe subscription ID cannot be blank");
        stripeClient.v1().subscriptions().cancel(subscriptionId);
    }

    public Session createSubscriptionPortalSession(final PlatformUser platformUser,
                                                   final String stripePriceId) throws StripeException {
        final Customer customer = getOrCreateCustomer(platformUser);
        if (claimManager.lockCustomer(customer.getId())) {
            try {
                final PlatformUserTier targetTier = platformUserTierService.resolvePlatformUserTier(stripePriceId);
                if (targetTier != null && !targetTier.isActive()) {
                    throw new UnsupportedOperationException("This subscription tier is inactive.");
                }
                if (targetTier == null || targetTier.isSameTier(platformUser.getTier())) {
                    String message = null;
                    if (targetTier == null) {
                        message = "Unable to create or update subscription, a valid tier is required";
                    } else if (targetTier.isSameTier(platformUser.getTier())) {
                        message = "Unable to create or update subscription, tier is already applied to user";
                    }
                    log.warn(message);
                    throw new UnsupportedOperationException(message);
                }
                final List<Subscription> subscriptions = findActiveSubscriptionsByCustomerId(customer.getId());
                Subscription subscription;
                if (ListUtils.emptyIfNull(subscriptions).isEmpty()) {
                    final SubscriptionCreateParams subParams =
                            SubscriptionCreateParams.builder()
                                                    .setCustomer(customer.getId())
                                                    .addItem(SubscriptionCreateParams.Item.builder()
                                                                                          .setPrice(
                                                                                                  platformUserTierService.resolveStarterTier()
                                                                                                                         .getStripePriceId())
                                                                                          .build())
                                                    .build();
                    subscription = stripeClient.v1().subscriptions().create(subParams);
                } else {
                    subscription = subscriptions.getFirst();
                }
                final String portalReturnUrl = authServerOrigin + "/platform/subscription/portal-return?subscription_id="
                                               + subscription.getId();
                final SessionCreateParams params =
                        SessionCreateParams.builder()
                                           .setCustomer(customer.getId())
                                           .setReturnUrl(frontendOrigin + "/subscriptions")
                                           .setFlowData(FlowData.builder()
                                                                .setType(FlowData.Type.SUBSCRIPTION_UPDATE_CONFIRM)
                                                                .setAfterCompletion(AfterCompletion.builder()
                                                                                                   .setType(AfterCompletion.Type.REDIRECT)
                                                                                                   .setRedirect(Redirect.builder()
                                                                                                                        .setReturnUrl(portalReturnUrl)
                                                                                                                        .build())
                                                                                                   .build())
                                                                .setSubscriptionUpdateConfirm(SubscriptionUpdateConfirm.builder()
                                                                                                                       .setSubscription(subscription.getId())
                                                                                                                       .addItem(
                                                                                                                               SubscriptionUpdateConfirm.Item.builder()
                                                                                                                                                             .setId(subscription.getItems()
                                                                                                                                                                                .getData()
                                                                                                                                                                                .getFirst()
                                                                                                                                                                                .getId())
                                                                                                                                                             .setPrice(
                                                                                                                                                                     targetTier.getStripePriceId())
                                                                                                                                                             .setQuantity(
                                                                                                                                                                     1L)
                                                                                                                                                             .build())
                                                                                                                       .build())
                                                                .build())
                                           .build();
                final boolean paymentMethodRequired = targetTier.getPrice() > 0 && !hasDefaultPaymentMethod(customer, subscription);
                final Session confirmation = stripeClient.v1().billingPortal().sessions().create(params);
                return paymentMethodRequired ? createPaymentMethodPortalSession(customer.getId(), confirmation) : confirmation;
            } catch (Exception e) {
                log.error("Unable to create subscription portal", e);
                throw e;
            } finally {
                claimManager.unlockCustomer(customer.getId());
            }
        } else {
            log.info("Customer account {} is currently being processed by another thread", customer.getId());
            throw new InternalServerErrorException("Customer account is processing updates.");
        }
    }

    private boolean hasDefaultPaymentMethod(final Customer customer, final Subscription subscription) {
        return StringUtils.isNotBlank(subscription.getDefaultPaymentMethod()) || StringUtils.isNotBlank(subscription.getDefaultSource())
               || (customer.getInvoiceSettings() != null && StringUtils.isNotBlank(customer.getInvoiceSettings().getDefaultPaymentMethod()))
               || StringUtils.isNotBlank(customer.getDefaultSource());
    }

    private Session createPaymentMethodPortalSession(final String customerId, final Session confirmation) throws StripeException {
        final SessionCreateParams params = SessionCreateParams.builder()
                                                              .setCustomer(customerId)
                                                              .setConfiguration(confirmation.getConfiguration())
                                                              .setReturnUrl(frontendOrigin + "/subscriptions")
                                                              .setFlowData(FlowData.builder()
                                                                                   .setType(FlowData.Type.PAYMENT_METHOD_UPDATE)
                                                                                   .setAfterCompletion(AfterCompletion.builder()
                                                                                                                      .setType(AfterCompletion.Type.REDIRECT)
                                                                                                                      .setRedirect(Redirect.builder()
                                                                                                                                           .setReturnUrl(confirmation.getUrl())
                                                                                                                                           .build())
                                                                                                                      .build())
                                                                                   .build())
                                                              .build();
        return stripeClient.v1().billingPortal().sessions().create(params);
    }

    public void refundInvoice(final String invoiceId) throws StripeException {
        Assert.hasText(invoiceId, "Stripe invoice ID cannot be blank");
        final InvoicePaymentListParams params = InvoicePaymentListParams.builder()
                                                                        .setInvoice(invoiceId)
                                                                        .setStatus(InvoicePaymentListParams.Status.PAID)
                                                                        .build();
        for (final InvoicePayment invoicePayment : stripeClient.v1().invoicePayments().list(params).autoPagingIterable()) {
            final InvoicePayment.Payment payment = invoicePayment.getPayment();
            if (invoicePayment.getAmountPaid() <= 0 || (!"payment_intent".equals(payment.getType()))) {
                continue;
            }
            final RefundListParams refundListParams = RefundListParams.builder()
                                                                      .setPaymentIntent(payment.getPaymentIntent())
                                                                      .build();

            boolean shouldRefund = true;
            // we don't issue partial refunds, only one refund will ever exist.
            for (final Refund refund : stripeClient.v1().refunds().list(refundListParams).autoPagingIterable()) {
                if (!refund.getStatus().equals("failed") && !refund.getStatus().equals("canceled")) {
                    shouldRefund = false;
                    break;
                }
            }

            if (shouldRefund) {
                final RefundCreateParams refundCreateParams = RefundCreateParams.builder()
                                                                                .setPaymentIntent(payment.getPaymentIntent())
                                                                                .setCharge(payment.getCharge())
                                                                                .setAmount(invoicePayment.getAmountPaid())
                                                                                .build();
                final RequestOptions options = RequestOptions.builder()
                                                             .setIdempotencyKey("refund-invoice-payment-" + invoicePayment.getId())
                                                             .build();
                stripeClient.v1().refunds().create(refundCreateParams, options);
            }
        }
    }

    public String getPriceIdFromSubscription(final Subscription subscription) {
        if (subscription.getItems() != null && subscription.getItems().getData() != null
            && !subscription.getItems().getData().isEmpty()) {
            final SubscriptionItem subscriptionItem = subscription.getItems().getData().getFirst();
            if (subscriptionItem != null && subscriptionItem.getPrice() != null) {
                return subscriptionItem.getPrice().getId();
            }
        }
        return null;
    }

    public void processDuplicateSubscriptions(final List<Subscription> subscriptions) throws StripeException {
        for (final Subscription duplicate : subscriptions) {
            if (duplicate.getLatestInvoice() != null) {
                this.refundInvoice(duplicate.getLatestInvoice());
            }
            this.cancelSubscription(duplicate.getId());
            log.info("Refunded duplicate subscription {}", duplicate.getId());
        }
    }

}

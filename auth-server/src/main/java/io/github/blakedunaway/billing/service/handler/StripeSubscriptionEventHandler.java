package io.github.blakedunaway.billing.service.handler;

import com.stripe.model.StripeObject;
import com.stripe.model.Subscription;
import io.github.blakedunaway.billing.model.PlatformUserTierState;
import io.github.blakedunaway.authserver.business.model.user.PlatformUserTier;
import io.github.blakedunaway.authserver.business.service.PlatformUserTierService;
import io.github.blakedunaway.billing.model.StripeSubscriptionContext;
import io.github.blakedunaway.billing.model.StripeEventMetaData;
import io.github.blakedunaway.billing.model.enums.StripeSupportedEventTypes;
import io.github.blakedunaway.billing.service.StripeService;
import io.github.blakedunaway.billing.service.StripeCustomerService;
import io.github.blakedunaway.billing.service.errors.exceptions.StripeContextException;
import io.github.blakedunaway.billing.service.errors.exceptions.StripeObjectTypeMismatchException;
import io.github.blakedunaway.billing.service.errors.exceptions.StripeRuntimeException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class StripeSubscriptionEventHandler extends StripeEventHandler<StripeSubscriptionContext> {

    private final StripeService stripeService;

    private final StripeCustomerService stripeCustomerService;

    private final PlatformUserTierService platformUserTierService;

    @Override
    public StripeSubscriptionContext prepareContext(final StripeEventMetaData metaData) {
        final StripeObject event = metaData.getStripeObject();
        if (event instanceof Subscription) {
            String priceId = null;
            try {
                final List<Subscription> subscriptions = stripeService.findActiveSubscriptionsByCustomerId(metaData.getCustomerId());
                final PlatformUserTierState user = stripeCustomerService.findTierStateByStripeCustomerId(metaData.getCustomerId());
                final PlatformUserTier targetTier;
                if (subscriptions.isEmpty()) {
                    targetTier = platformUserTierService.resolveStarterTier();
                } else {
                    priceId = stripeService.getPriceIdFromSubscription(subscriptions.getFirst());
                    targetTier = platformUserTierService.resolvePlatformUserTier(priceId);
                }
                final StripeSubscriptionContext context = new StripeSubscriptionContext(metaData, user, targetTier);
                super.validate(context);
                if (subscriptions.size() > 1) {
                    stripeService.processDuplicateSubscriptions(subscriptions.subList(1, subscriptions.size()));
                }
                return context;
            } catch (final StripeRuntimeException failure) {
                throw failure;
            } catch (final Exception failure) {
                final StripeContextException contextFailure = new StripeContextException(metaData.getCustomerId(), priceId);
                contextFailure.initCause(failure);
                throw contextFailure;
            }
        } else {
            throw new StripeObjectTypeMismatchException(Subscription.class.getTypeName(), event.getClass().getTypeName());
        }
    }

    @Override
    public boolean supportsEventType(String eventType) {
        return StripeSupportedEventTypes.SUBSCRIPTION.getEventNames().contains(eventType);
    }

}

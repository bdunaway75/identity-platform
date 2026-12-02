package io.github.blakedunaway.billing.validation;

import io.github.blakedunaway.billing.model.StripeEventContext;
import io.github.blakedunaway.authserver.business.model.user.PlatformUserTier;
import io.github.blakedunaway.billing.service.errors.exceptions.StripeTierNotFoundException;
import io.github.blakedunaway.billing.service.errors.exceptions.StripeUserNotFoundException;
import org.springframework.stereotype.Component;

@Component
public class StripeEventContextValidator {

    public void validate(StripeEventContext stripeEventContext) {
        if (stripeEventContext.currentPlatformUser() == null || stripeEventContext.currentPlatformUser().id() == null) {
            throw new StripeUserNotFoundException(stripeEventContext);
        }

        final PlatformUserTier targetTier = stripeEventContext.targetTier();
        if (targetTier == null || targetTier.getId() == null) {
            throw new StripeTierNotFoundException(stripeEventContext);
        }

    }

}

package io.github.blakedunaway.billing.api;

import com.stripe.exception.StripeException;
import io.github.blakedunaway.authserver.business.model.user.PlatformUser;
import io.github.blakedunaway.billing.service.StripeService;
import io.github.blakedunaway.billing.service.StripeWebhookService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.constraints.NotBlank;
import jakarta.ws.rs.InternalServerErrorException;

@RestController
@RequestMapping("/platform/subscription")
@RequiredArgsConstructor
@Slf4j
public class PlatformUserSubscriptionController {

    private final StripeWebhookService stripeWebhookService;

    private final StripeService stripeService;

    @PreAuthorize("hasRole('PLATFORM_USER')")
    @PostMapping("/portal")
    public ResponseEntity<String> createSubscriptionPortalSession(@AuthenticationPrincipal final PlatformUser platformUser,
                                                                  @NotBlank @RequestBody final String stripePriceId) throws StripeException {
        if (platformUser.isDemoUser()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Subscription changes are disabled for demo accounts.");
        }
        try {
            final com.stripe.model.billingportal.Session session = stripeService.createSubscriptionPortalSession(platformUser, stripePriceId);
            return ResponseEntity.ok(session.getUrl());
        } catch (final UnsupportedOperationException failure) {
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(failure.getMessage());
        } catch (final InternalServerErrorException failure) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(failure.getMessage());
        }
    }

    @PostMapping("/billing-webhook")
    public ResponseEntity<String> handleWebhook(@RequestBody String payload, @RequestHeader("Stripe-Signature") String signatureHeader) {
        try {
            final HttpStatus status = stripeWebhookService.handleStripeEvent(payload, signatureHeader);
            return ResponseEntity.status(status).build();
        } catch (Exception e) {
            log.error("Stripe billing webhook processing failed.", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }


    @GetMapping("/portal-return")
    public ResponseEntity<String> handlePortalReturn(@RequestParam("subscription_id") final String subscriptionId) {
        return stripeService.handlePortalReturn(subscriptionId);
    }

}

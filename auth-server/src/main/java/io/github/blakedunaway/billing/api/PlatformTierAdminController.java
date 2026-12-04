package io.github.blakedunaway.billing.api;

import io.github.blakedunaway.authserver.business.api.dto.request.PlatformUserTierRequest;
import io.github.blakedunaway.authserver.business.api.dto.response.PlatformUserTierResponse;
import io.github.blakedunaway.authserver.business.model.user.PlatformUserTier;
import io.github.blakedunaway.authserver.business.service.PlatformUserTierService;
import io.github.blakedunaway.billing.service.StripeTierSynchronizationService;
import io.github.blakedunaway.billing.service.StripeService;
import com.stripe.exception.StripeException;
import lombok.extern.slf4j.Slf4j;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.UUID;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/platform/api/admin/tiers")
@PreAuthorize("hasRole('PLATFORM_ADMIN') and hasAuthority('PLATFORM_ADMIN_ACCESS')")
@RequiredArgsConstructor
@Slf4j
public class PlatformTierAdminController {
    private final PlatformUserTierService tierService;

    private final StripeTierSynchronizationService synchronizationService;

    private final StripeService stripeService;

    @GetMapping
    public ResponseEntity<List<PlatformUserTierResponse>> list() {
        return ResponseEntity.ok(tierService.findAllTiers().stream().map(PlatformUserTierResponse::fromModel).toList());
    }

    @PostMapping
    public ResponseEntity<?> create(@Valid @RequestBody final PlatformUserTierRequest request) {
        try {
            final PlatformUserTier saved = tierService.saveTier(request.toModel());
            return ResponseEntity.status(HttpStatus.CREATED).body(PlatformUserTierResponse.fromModel(saved));
        } catch (final IllegalArgumentException failure) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", failure.getMessage()));
        } catch (final DataIntegrityViolationException failure) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", "The tier conflicts with the existing catalog. Refresh and try again."));
        }
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> update(@PathVariable final UUID id,
                                                          @Valid @RequestBody final PlatformUserTierRequest request) {
        final PlatformUserTier current = tierService.findTierById(id);
        if (current == null) {
            return ResponseEntity.notFound().build();
        }
        try {
            if (request.baseTier() && !current.isBaseTier() && stripeService.hasActiveSubscriptionsForTier(current)) {
                return ResponseEntity.status(HttpStatus.CONFLICT)
                        .body(Map.of("message", "This tier cannot be the base tier while it has active subscriptions."));
            }
            final PlatformUserTier saved = tierService.saveTier(request.toModel(id, current.getStripePriceId(), current.getStripeProductId()));
            return ResponseEntity.ok(PlatformUserTierResponse.fromModel(saved));
        } catch (final IllegalArgumentException failure) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", failure.getMessage()));
        } catch (final DataIntegrityViolationException failure) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", "The tier conflicts with the existing catalog. Refresh and try again."));
        } catch (final StripeException failure) {
            log.error("Unable to check active subscriptions before making tier {} the base tier.", id, failure);
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(Map.of("message", "Unable to verify subscriptions with Stripe. The base tier was not changed."));
        }
    }

    @PostMapping("/synchronize")
    public ResponseEntity<String> synchronize() {
        try {
            synchronizationService.synchronize();
            return ResponseEntity.ok("Tiers synchronized with Stripe.");
        } catch (final IllegalStateException failure) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(failure.getMessage());
        }
    }
}

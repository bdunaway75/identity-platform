package io.github.blakedunaway.billing.api;

import io.github.blakedunaway.authserver.business.api.dto.request.PlatformUserTierRequest;
import io.github.blakedunaway.authserver.business.api.dto.response.PlatformUserTierResponse;
import io.github.blakedunaway.authserver.business.model.user.PlatformUserTier;
import io.github.blakedunaway.authserver.business.service.PlatformUserTierService;
import io.github.blakedunaway.billing.service.StripeTierSynchronizationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.UUID;
import java.util.List;

@RestController
@RequestMapping("/platform/api/admin/tiers")
@PreAuthorize("hasRole('PLATFORM_ADMIN') and hasAuthority('PLATFORM_ADMIN_ACCESS')")
@RequiredArgsConstructor
public class PlatformTierAdminController {
    private final PlatformUserTierService tierService;

    private final StripeTierSynchronizationService synchronizationService;

    @GetMapping
    public ResponseEntity<List<PlatformUserTierResponse>> list() {
        return ResponseEntity.ok(tierService.findAllTiers().stream().map(PlatformUserTierResponse::fromModel).toList());
    }

    @PostMapping
    public ResponseEntity<PlatformUserTierResponse> create(@Valid @RequestBody final PlatformUserTierRequest request) {
        final PlatformUserTier saved = tierService.saveTier(request.toModel());
        return ResponseEntity.status(HttpStatus.CREATED).body(PlatformUserTierResponse.fromModel(saved));
    }

    @PutMapping("/{id}")
    public ResponseEntity<PlatformUserTierResponse> update(@PathVariable final UUID id,
                                                          @Valid @RequestBody final PlatformUserTierRequest request) {
        final PlatformUserTier current = tierService.findTierById(id);
        if (current == null) {
            return ResponseEntity.notFound().build();
        }
        final PlatformUserTier saved = tierService.saveTier(request.toModel(id, current.getStripePriceId(), current.getStripeProductId()));
        return ResponseEntity.ok(PlatformUserTierResponse.fromModel(saved));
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

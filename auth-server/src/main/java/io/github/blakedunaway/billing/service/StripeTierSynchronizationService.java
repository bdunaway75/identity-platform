package io.github.blakedunaway.billing.service;

import com.stripe.StripeClient;
import com.stripe.exception.InvalidRequestException;
import com.stripe.exception.StripeException;
import com.stripe.model.Price;
import com.stripe.model.Product;
import com.stripe.net.RequestOptions;
import com.stripe.param.PriceCreateParams;
import com.stripe.param.PriceListParams;
import com.stripe.param.PriceUpdateParams;
import com.stripe.param.ProductCreateParams;
import com.stripe.param.ProductCreateParams.DefaultPriceData;
import com.stripe.param.ProductCreateParams.DefaultPriceData.Recurring;
import com.stripe.param.ProductListParams;
import com.stripe.param.ProductUpdateParams;
import com.stripe.param.common.EmptyParam;
import io.github.blakedunaway.authserver.business.model.user.PlatformUserTier;
import io.github.blakedunaway.authserver.business.service.PlatformUserTierService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class StripeTierSynchronizationService {

    private final PlatformUserTierService tierService;

    private final StripeClient stripeClient;

    public synchronized void synchronize() {
        final List<PlatformUserTier> tiers = tierService.findAllTiers();
        final Set<String> knownProducts = new HashSet<>();
        for (final PlatformUserTier tier : tiers) {
            knownProducts.add("platform-tier-" + tier.getId());
            if (StringUtils.isNotBlank(tier.getStripeProductId())) {
                knownProducts.add(tier.getStripeProductId());
            }
        }
        int failed = 0;
        for (final PlatformUserTier tier : tiers) {
            try {
                synchronizeTier(tier, knownProducts);
            } catch (final Exception failure) {
                failed++;
                log.error("Unable to synchronize platform tier {} ({}) to Stripe.",
                          tier.getName(), tier.getId(), failure);
            }
        }
        int imported = 0;
        try {
            //archived products must also be discovered.
            for (final Product product : stripeClient.v1().products().list(ProductListParams.builder().setLimit(100L).build()).autoPagingIterable()) {
                if (knownProducts.contains(product.getId())) {
                    continue;
                }
                try {
                    if (product.getDefaultPrice() == null) {
                        continue;
                    }
                    final Price price = stripeClient.v1().prices().retrieve(product.getDefaultPrice());
                    tierService.saveTier(PlatformUserTier.builder()
                                                         .stripeProductId(product.getId())
                                                         .stripePriceId(price.getId())
                                                         .name(product.getName())
                                                         .description(product.getDescription())
                                                         .price(Math.toIntExact(price.getUnitAmount() / 100))
                                                         .active(false)
                                                         .build());
                    imported++;
                    knownProducts.add(product.getId());
                    log.info("Imported Stripe product {} as an inactive tier with zero usage limits.", product.getId());
                } catch (final Exception failure) {
                    failed++;
                    log.error("Unable to import Stripe product {} as a platform tier.", product.getId(), failure);
                }
            }
        } catch (final Exception failure) {
            failed++;
            log.error("Unable to list Stripe products for tier synchronization.", failure);
        }
        log.info("Tier synchronization checked {} existing tiers, imported {} products, and encountered {} failures.",
                 tiers.size(),
                 imported,
                 failed);
        if (failed > 0) {
            throw new IllegalStateException("Unable to synchronize " + failed + " tier(s) with Stripe. Check the logs and retry synchronization.");
        }
    }

    private void synchronizeTier(final PlatformUserTier tier, final Set<String> knownProducts) throws StripeException {
        Price price = null;
        if (StringUtils.isNotBlank(tier.getStripePriceId())) {
            try {
                price = stripeClient.v1().prices().retrieve(tier.getStripePriceId());
                knownProducts.add(price.getProduct());
            } catch (final InvalidRequestException failure) {
                if (!"resource_missing".equals(failure.getCode())) {
                    throw failure;
                }
            }
        }
        final Product product = price == null ? getOrCreateProduct(tier) : stripeClient.v1().products().retrieve(price.getProduct());
        knownProducts.add(product.getId());
        // Tag the old price before replacing the database reference, so existing subscriptions still resolve.
        if (price != null && !matches(price, tier)) {
            associatePrice(price, tier);
        } else if (price == null && product.getDefaultPrice() != null) {
            price = stripeClient.v1().prices().retrieve(product.getDefaultPrice());
        }
        if (price == null || !matches(price, tier)) {
            price = findOrCreatePrice(product.getId(), tier);
        }
        associatePrice(price, tier);
        if (tier.isActive() && !Boolean.TRUE.equals(price.getActive())) {
            stripeClient.v1().prices().update(price.getId(), PriceUpdateParams.builder().setActive(true).build());
        }

        final ProductUpdateParams.Builder update = ProductUpdateParams.builder()
                                                                      .setActive(tier.isActive())
                                                                      .setName(tier.getName())
                                                                      .setDefaultPrice(price.getId());
        if (StringUtils.isBlank(tier.getDescription())) {
            update.setDescription(EmptyParam.EMPTY);
        } else {
            update.setDescription(tier.getDescription());
        }
        stripeClient.v1().products().update(product.getId(), update.build());
        if (!Objects.equals(tier.getStripePriceId(), price.getId()) || !Objects.equals(tier.getStripeProductId(), product.getId())) {
            tierService.updateStripeReferences(tier.getId(), price.getId(), product.getId());
        }
        log.debug("Synchronized platform tier {} ({}) to Stripe price {}.", tier.getName(), tier.getId(), price.getId());
    }

    private boolean matches(final Price price, final PlatformUserTier tier) {
        return Objects.equals(price.getUnitAmount(), tier.getPrice() * 100L);
    }

    private void associatePrice(final Price price, final PlatformUserTier tier) throws StripeException {
        if (!tier.getId().toString().equals(price.getMetadata().get("platformUserTierId"))) {
            //in the case we update a subscriptions price, subscriptions that still reference the old price must still be able to resolve to the associated tier.
            stripeClient.v1()
                        .prices()
                        .update(price.getId(), PriceUpdateParams.builder().putMetadata("platformUserTierId", tier.getId().toString()).build());
        }
    }

    private Price findOrCreatePrice(final String productId, final PlatformUserTier tier) throws StripeException {
        final PriceListParams list = PriceListParams.builder().setProduct(productId).setActive(true).build();
        for (final Price candidate : stripeClient.v1().prices().list(list).autoPagingIterable()) {
            if (matches(candidate, tier)) {
                return candidate;
            }
        }
        final long amount = tier.getPrice() * 100L;
        final Price price = stripeClient.v1().prices().create(PriceCreateParams.builder()
                                                                               .setProduct(productId).setCurrency("usd").setUnitAmount(amount)
                                                                               .setRecurring(PriceCreateParams.Recurring.builder()
                                                                                                                        .setInterval(PriceCreateParams.Recurring.Interval.MONTH)
                                                                                                                        .build())
                                                                               .putMetadata("platformUserTierId", tier.getId().toString()).build(),
                                                              RequestOptions.builder()
                                                                            .setIdempotencyKey("tier-price-" + productId + "-" + amount)
                                                                            .build());
        log.info("Created Stripe price {} for platform tier {} at {} USD per month.", price.getId(), tier.getId(), tier.getPrice());
        return price;
    }

    private Product getOrCreateProduct(final PlatformUserTier tier) throws StripeException {
        if (StringUtils.isNotBlank(tier.getStripeProductId())) {
            try {
                return stripeClient.v1().products().retrieve(tier.getStripeProductId());
            } catch (final InvalidRequestException failure) {
                if (!"resource_missing".equals(failure.getCode())) {
                    throw failure;
                }
            }
        }
        final String productId = "platform-tier-" + tier.getId();
        try {
            return stripeClient.v1().products().retrieve(productId);
        } catch (final InvalidRequestException failure) {
            if (!"resource_missing".equals(failure.getCode())) {
                throw failure;
            }
        }
        final ProductCreateParams.Builder params = ProductCreateParams.builder().setId(productId).setName(tier.getName()).setActive(tier.isActive())
                                                                      .setDefaultPriceData(DefaultPriceData.builder()
                                                                                                           .setCurrency("usd")
                                                                                                           .setUnitAmount(tier.getPrice() * 100L)
                                                                                                           .setRecurring(Recurring.builder()
                                                                                                                                  .setInterval(
                                                                                                                                          Recurring.Interval.MONTH)
                                                                                                                                  .build())
                                                                                                           .build());
        if (StringUtils.isNotBlank(tier.getDescription())) {
            params.setDescription(tier.getDescription());
        }
        return stripeClient.v1().products().create(params.build(), RequestOptions.builder()
                                                                                 .setIdempotencyKey("create-" + productId).build());
    }

}

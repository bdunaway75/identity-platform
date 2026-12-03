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
import com.stripe.param.ProductUpdateParams;
import com.stripe.param.common.EmptyParam;
import io.github.blakedunaway.authserver.business.model.user.PlatformUserTier;
import io.github.blakedunaway.authserver.business.service.PlatformUserTierService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.Objects;

@Service
@RequiredArgsConstructor
@Slf4j
public class StripeTierSynchronizationService {
    private final PlatformUserTierService tierService;
    private final StripeClient stripeClient;

    public synchronized void synchronize() {
        int failed = 0;
        for (final PlatformUserTier tier : tierService.findAllTiers()) {
            try {
                synchronizeTier(tier);
            } catch (final Exception failure) {
                failed++;
                log.error("Unable to synchronize platform tier {} ({}) to Stripe.",
                        tier.getName(), tier.getId(), failure);
            }
        }
        if (failed > 0) {
            throw new IllegalStateException("Unable to synchronize " + failed + " tier(s) with Stripe. Check the logs and retry synchronization.");
        }
    }

    private void synchronizeTier(final PlatformUserTier tier) throws StripeException {
        Price price = null;
        if (StringUtils.isNotBlank(tier.getStripePriceId())) {
            try {
                price = stripeClient.v1().prices().retrieve(tier.getStripePriceId());
            } catch (final InvalidRequestException failure) {
                if (!"resource_missing".equals(failure.getCode())) {
                    throw failure;
                }
            }
        }
        final Product product = price == null ? getOrCreateProduct(tier) : stripeClient.v1().products().retrieve(price.getProduct());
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

        final ProductUpdateParams.Builder update = ProductUpdateParams.builder()
                .setActive(true).setName(tier.getName()).setDefaultPrice(price.getId());
        if (StringUtils.isBlank(tier.getDescription())) {
            update.setDescription(EmptyParam.EMPTY);
        } else {
            update.setDescription(tier.getDescription());
        }
        stripeClient.v1().products().update(product.getId(), update.build());
        if (!Objects.equals(tier.getStripePriceId(), price.getId())) {
            tierService.updateStripePriceId(tier.getId(), price.getId());
        }
        log.debug("Synchronized platform tier {} ({}) to Stripe price {}.", tier.getName(), tier.getId(), price.getId());
    }

    private boolean matches(final Price price, final PlatformUserTier tier) {
        return Objects.equals(price.getUnitAmount(), tier.getPrice() * 100L);
    }

    private void associatePrice(final Price price, final PlatformUserTier tier) throws StripeException {
        if (!tier.getId().toString().equals(price.getMetadata().get("platformUserTierId"))) {
            //in the case we update a subscriptions price, subscriptions that still reference the old price must still be able to resolve to the associated tier.
            stripeClient.v1().prices().update(price.getId(), PriceUpdateParams.builder().putMetadata("platformUserTierId", tier.getId().toString()).build());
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
                .setRecurring(PriceCreateParams.Recurring.builder().setInterval(PriceCreateParams.Recurring.Interval.MONTH).build())
                .putMetadata("platformUserTierId", tier.getId().toString()).build(),
                RequestOptions.builder().setIdempotencyKey("tier-price-" + productId + "-" + amount).build());
        log.info("Created Stripe price {} for platform tier {} at {} USD per month.", price.getId(), tier.getId(), tier.getPrice());
        return price;
    }

    private Product getOrCreateProduct(final PlatformUserTier tier) throws StripeException {
        final String productId = "platform-tier-" + tier.getId();
        try {
            return stripeClient.v1().products().retrieve(productId);
        } catch (final InvalidRequestException failure) {
            if (!"resource_missing".equals(failure.getCode())) {
                throw failure;
            }
        }
        final ProductCreateParams.Builder params = ProductCreateParams.builder().setId(productId).setName(tier.getName())
                .setDefaultPriceData(DefaultPriceData.builder().setCurrency("usd").setUnitAmount(tier.getPrice() * 100L)
                        .setRecurring(Recurring.builder().setInterval(Recurring.Interval.MONTH).build()).build());
        if (StringUtils.isNotBlank(tier.getDescription())) {
            params.setDescription(tier.getDescription());
        }
        return stripeClient.v1().products().create(params.build(), RequestOptions.builder()
                .setIdempotencyKey("create-" + productId).build());
    }
}

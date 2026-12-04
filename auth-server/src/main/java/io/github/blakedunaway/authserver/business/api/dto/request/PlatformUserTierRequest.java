package io.github.blakedunaway.authserver.business.api.dto.request;

import io.github.blakedunaway.authserver.business.model.user.PlatformUserTier;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record PlatformUserTierRequest(
        @NotBlank
        String name,

        @NotNull
        @Min(0)
        Integer price,

        String description,

        @NotNull
        @Min(0)
        Integer tierOrder,

        @NotNull
        @Min(0)
        Integer allowedNumberOfRegisteredClients,

        @NotNull
        @Min(0)
        Integer allowedNumberOfGlobalUsers,

        @NotNull
        @Min(0)
        Integer allowedNumberOfGlobalScopes,

        @NotNull
        @Min(0)
        Integer allowedNumberOfGlobalAuthorities,

        @NotNull
        Boolean active
) {


    public PlatformUserTier toModel() {
        return this.toModel(null, null, null);
    }

    public PlatformUserTier toModel(final UUID id, final String stripePriceId, final String stripeProductId) {
        return PlatformUserTier.builder()
                               .id(id)
                               .stripePriceId(stripePriceId)
                               .stripeProductId(stripeProductId)
                               .active(active)
                               .name(name)
                               .price(price)
                               .description(description)
                               .tierOrder(tierOrder)
                               .allowedNumberOfRegisteredClients(allowedNumberOfRegisteredClients)
                               .allowedNumberOfGlobalUsers(allowedNumberOfGlobalUsers)
                               .allowedNumberOfGlobalScopes(allowedNumberOfGlobalScopes)
                               .allowedNumberOfGlobalAuthorities(allowedNumberOfGlobalAuthorities)
                               .build();
    }

}

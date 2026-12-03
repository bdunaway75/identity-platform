package io.github.blakedunaway.authserver.business.model.user;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.util.UUID;

@Getter
@Builder(toBuilder = true)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class PlatformUserTier {

    private final UUID id;

    private final String stripePriceId;

    private final String stripeProductId;

    @Builder.Default
    private final boolean active = true;

    private final boolean baseTier;

    private final String name;

    private final int price;

    private final String description;

    private final int allowedNumberOfRegisteredClients;

    private final int allowedNumberOfGlobalUsers;

    private final int allowedNumberOfGlobalScopes;

    private final int allowedNumberOfGlobalAuthorities;

    public boolean isHigherThan(final PlatformUserTier other) {
        return other != null && price > other.getPrice();
    }

    public boolean isLowerThan(final PlatformUserTier other) {
        return other != null && price < other.getPrice();
    }

    public boolean isSameTier(final PlatformUserTier other) {
        return other != null && id != null && id.equals(other.getId());
    }

}

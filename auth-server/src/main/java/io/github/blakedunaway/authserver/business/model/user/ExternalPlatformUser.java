package io.github.blakedunaway.authserver.business.model.user;

import io.github.blakedunaway.authserver.business.model.enums.PlatformUserProvider;
import lombok.Getter;
import org.springframework.util.Assert;

import java.time.LocalDateTime;

@Getter
public final class ExternalPlatformUser extends PlatformUser {

    private final String providerUserId;

    ExternalPlatformUser(final String providerUserId) {
        Assert.hasText(providerUserId, "Provider user ID is required");
        this.providerUserId = providerUserId;
    }

    public static PlatformUser create(final String email, final PlatformUserProvider provider,
                                      final String providerUserId, final PlatformUserTier tier) {
        final LocalDateTime now = LocalDateTime.now();
        return verified().email(email).provider(provider, providerUserId).tier(tier).createdAt(now).updatedAt(now).build();
    }

    @Override
    protected void validateCredentials() {
        Assert.isNull(getPasswordHash(), "External accounts do not use a local password");
    }
}

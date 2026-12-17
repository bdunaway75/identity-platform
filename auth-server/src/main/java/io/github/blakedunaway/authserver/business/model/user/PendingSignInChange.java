package io.github.blakedunaway.authserver.business.model.user;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

public record PendingSignInChange(
        String state,
        UUID userId,
        String passwordHash,
        Instant expiresAt
) implements Serializable {
}

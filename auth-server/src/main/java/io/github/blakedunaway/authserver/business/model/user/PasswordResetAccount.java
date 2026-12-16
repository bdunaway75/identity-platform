package io.github.blakedunaway.authserver.business.model.user;

import io.github.blakedunaway.authserver.business.model.enums.PlatformUserProvider;

import java.util.UUID;

public record PasswordResetAccount(UUID userId, String email, PlatformUserProvider provider, String passwordHash) {
}

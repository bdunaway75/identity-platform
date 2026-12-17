package io.github.blakedunaway.authserver.business.api.dto.request;

import io.github.blakedunaway.authserver.business.model.enums.PlatformUserProvider;

import jakarta.validation.constraints.NotNull;

public record SignInMethodRequest(
        @NotNull
        PlatformUserProvider provider,

        String currentPassword,

        String password,

        String confirmPassword
) {
}

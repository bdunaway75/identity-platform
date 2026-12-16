package io.github.blakedunaway.authserver.business.model.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum PlatformUserProvider {
    INTERNAL("email and password"),
    GOOGLE("Google");

    private final String displayName;
}

package io.github.blakedunaway.authserver.security.exception;

import io.github.blakedunaway.authserver.business.model.enums.PlatformUserProvider;
import org.springframework.security.core.AuthenticationException;

public class PlatformProviderMismatchException extends AuthenticationException {

    public PlatformProviderMismatchException(final PlatformUserProvider registeredProvider) {
        super("This email is already registered. Sign in with " + registeredProvider.getDisplayName() + ".");
    }
}

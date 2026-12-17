package io.github.blakedunaway.authserver.business.service;

import io.github.blakedunaway.authserver.business.model.enums.PlatformUserProvider;
import io.github.blakedunaway.authserver.business.model.user.PendingSignInChange;
import io.github.blakedunaway.authserver.business.model.user.PlatformUser;
import io.github.blakedunaway.authserver.integration.repository.implementation.PlatformUserRepository;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizationRequestRepository;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Map;

@Service
public class AccountService {

    private static final String PENDING_SIGN_IN_CHANGE = "pendingSignInChange";

    private final PlatformUserRepository users;

    private final PasswordEncoder passwords;

    private final DefaultOAuth2AuthorizationRequestResolver resolver;

    private final HttpSessionOAuth2AuthorizationRequestRepository requests = new HttpSessionOAuth2AuthorizationRequestRepository();

    @Value("${auth-server.validation.password-min-length}")
    private int minLength;

    @Value("${auth-server.validation.password-max-length}")
    private int maxLength;

    @Value("${auth-server.verification.code-ttl-ms:300000}")
    private long verificationMillis;

    public AccountService(final PlatformUserRepository users, final PasswordEncoder passwords, final ClientRegistrationRepository registrations) {
        this.users = users;
        this.passwords = passwords;
        resolver = new DefaultOAuth2AuthorizationRequestResolver(registrations, "/oauth2/authorization");
        resolver.setAuthorizationRequestCustomizer(builder -> builder.additionalParameters(Map.of("prompt", "select_account")));
    }

    public void updateName(final PlatformUser user, final String firstName, final String lastName) {
        users.updateProfile(user, firstName.strip(), lastName.strip());
    }

    public void switchToPassword(final PlatformUser user, final String password, final String confirmation) {
        if (user.getProvider() == PlatformUserProvider.INTERNAL) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a different sign-in method.");
        }
        if (StringUtils.isBlank(password) || password.length() < minLength || password.length() > maxLength) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                                              "Use a password between " + minLength + " and " + maxLength + " characters.");
        }
        if (!password.equals(confirmation)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Passwords do not match.");
        }
        if (!users.changeSignIn(user, PlatformUserProvider.INTERNAL, null, passwords.encode(password))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Your sign-in method changed. Refresh the page and try again.");
        }
    }

    public String beginGoogleChange(final PlatformUser user,
                                    final String currentPassword,
                                    final HttpServletRequest request,
                                    final HttpServletResponse response) {
        if (user.getProvider() == PlatformUserProvider.GOOGLE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a different sign-in method.");
        }
        if (StringUtils.isBlank(currentPassword) || !passwords.matches(currentPassword, user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Incorrect password. Try again.");
        }
        final OAuth2AuthorizationRequest google = resolver.resolve(request, "google");
        requests.saveAuthorizationRequest(google, request, response);
        final PendingSignInChange pending = new PendingSignInChange(google.getState(),
                                                                   user.getId(),
                                                                   user.getPasswordHash(),
                                                                   Instant.now().plusMillis(verificationMillis));
        request.getSession().setAttribute(PENDING_SIGN_IN_CHANGE, pending);
        return google.getAuthorizationRequestUri();
    }

    public boolean isChange(final HttpServletRequest request) {
        final HttpSession session = request.getSession(false);
        return session != null && session.getAttribute(PENDING_SIGN_IN_CHANGE) instanceof PendingSignInChange change
               && change.state().equals(request.getParameter("state"));
    }

    public void clearChange(final HttpServletRequest request) {
        request.getSession().removeAttribute(PENDING_SIGN_IN_CHANGE);
    }

    public PlatformUser finishChange(final HttpServletRequest request, final OidcIdToken token) {
        final PendingSignInChange change = (PendingSignInChange) request.getSession().getAttribute(PENDING_SIGN_IN_CHANGE);
        final PlatformUser user = users.loadPlatformUserById(change.userId());
        if (user == null || user.isLocked() || user.isExpired() || !user.isVerified()
            || !change.expiresAt().isAfter(Instant.now()) || user.getProvider() != PlatformUserProvider.INTERNAL
            || !user.getEmail().equalsIgnoreCase(token.getEmail())) {
            throw new OAuth2AuthenticationException("invalid_account_change");
        }
        if (!change.passwordHash().equals(user.getPasswordHash())
            || users.existsByProviderAndProviderUserId(PlatformUserProvider.GOOGLE, token.getSubject())
            || !users.changeSignIn(user, PlatformUserProvider.GOOGLE, token.getSubject(), null)) {
            throw new OAuth2AuthenticationException("invalid_account_change");
        }
        return user;
    }

}

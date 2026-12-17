package io.github.blakedunaway.authserver.business.service;

import io.github.blakedunaway.authserver.business.model.Authority;
import io.github.blakedunaway.authserver.business.model.enums.PlatformUserProvider;
import io.github.blakedunaway.authserver.business.model.user.PlatformUser;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.OidcUserInfo;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class PlatformOidcUserService implements OAuth2UserService<OidcUserRequest, OidcUser> {

    private final UserService userService;

    private final AccountService accounts;

    //Fascinating how spring deciphers which request is being used when the service is called.
    // You would think that this would just always be empty or null since it's a singleton, no! Spring magic via proxies!
    private final HttpServletRequest currentRequest;

    @Override
    public OidcUser loadUser(final OidcUserRequest request) {
        final PlatformUserProvider provider = PlatformUserProvider.valueOf(
                request.getClientRegistration().getRegistrationId().toUpperCase(Locale.ROOT));
        final String providerUserId = request.getIdToken().getSubject();
        final String email = request.getIdToken().getEmail();
        if (StringUtils.isBlank(email) || !Boolean.TRUE.equals(request.getIdToken().getEmailVerified())) {
            throw new OAuth2AuthenticationException("verified_email_required");
        }
        final PlatformUser user = accounts.isChange(currentRequest)
                                  ? accounts.finishChange(currentRequest, request.getIdToken())
                                  : userService.getOrCreatePlatformUser(email,
                                                                        provider,
                                                                        providerUserId,
                                                                        request.getIdToken().getGivenName(),
                                                                        request.getIdToken().getFamilyName());
        if (user.isLocked() || user.isExpired() || !user.isVerified()) {
            throw new OAuth2AuthenticationException("access_denied");
        }
        final OidcUserInfo localUserInfo = new OidcUserInfo(Map.of("platform_user_id", user.getId().toString()));
        return new DefaultOidcUser(user.getAuthorities().stream().map(Authority::toSimpleGrantedAuthority).toList(),
                                   request.getIdToken(),
                                   localUserInfo,
                                   "platform_user_id");
    }

}

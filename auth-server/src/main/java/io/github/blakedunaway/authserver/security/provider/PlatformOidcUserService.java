package io.github.blakedunaway.authserver.security.provider;

import io.github.blakedunaway.authserver.business.model.Authority;
import io.github.blakedunaway.authserver.business.model.enums.PlatformUserProvider;
import io.github.blakedunaway.authserver.business.model.user.PlatformUser;
import io.github.blakedunaway.authserver.business.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.OidcUserInfo;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class PlatformOidcUserService implements OAuth2UserService<OidcUserRequest, OidcUser> {

    private final UserService userService;

    @Override
    public OidcUser loadUser(final OidcUserRequest request) {
        final PlatformUserProvider provider = PlatformUserProvider.valueOf(
                request.getClientRegistration().getRegistrationId().toUpperCase(Locale.ROOT));
        final String providerUserId = request.getIdToken().getSubject();
        final PlatformUser user = userService.getOrCreatePlatformUser(provider, providerUserId);
        if (user.isLocked() || user.isExpired() || !user.isVerified()) {
            throw new OAuth2AuthenticationException("access_denied");
        }
        final OidcUserInfo localUserInfo = new OidcUserInfo(Map.of("platform_user_id", user.getId().toString()));
        return new DefaultOidcUser(user.getAuthorities().stream().map(Authority::toSimpleGrantedAuthority).toList(),
                                   request.getIdToken(), localUserInfo, "platform_user_id");
    }
}

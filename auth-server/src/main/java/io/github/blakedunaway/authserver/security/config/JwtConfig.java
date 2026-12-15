package io.github.blakedunaway.authserver.security.config;

import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import io.github.blakedunaway.authserver.business.model.enums.MetaDataKeys;
import io.github.blakedunaway.authserver.business.service.SigningKeyStore;
import io.github.blakedunaway.authserver.security.token.TokenHasher;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.config.annotation.web.configuration.OAuth2AuthorizationServerConfiguration;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.util.WebUtils;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.concurrent.ThreadLocalRandom;

import static io.github.blakedunaway.authserver.util.AuthenticationUtility.FINGERPRINT_CLAIM;
import static io.github.blakedunaway.authserver.util.AuthenticationUtility.FINGERPRINT_COOKIE;

@Configuration
public class JwtConfig {

    private static final SecureRandom RANDOM = new SecureRandom();

    @Bean
    AuthorizationServerSettings authorizationServerSettings(@Value("${auth-server.issuer}") final String issuer) {
        return AuthorizationServerSettings.builder().issuer(issuer).build();
    }

    // calling signingKeyStore.jwkSource() allows for the keys to be dynamically selected, each retrieval triggers a fresh query to shoot off.
    @Bean
    JWKSource<SecurityContext> javaWebKeySource(final SigningKeyStore signingKeyStore) {
        return signingKeyStore.jwkSource();
    }

    @Bean
    @Primary
    JwtDecoder javaWebTokenDecoder(final JWKSource<SecurityContext> javaWebKeySource) {
        return OAuth2AuthorizationServerConfiguration.jwtDecoder(javaWebKeySource);
    }

    @Bean
    JwtEncoder javaWebTokenEncoder(final SigningKeyStore signingKeyStore) {
        final NimbusJwtEncoder encoder = new NimbusJwtEncoder(signingKeyStore.jwkSource(true));
        encoder.setJwkSelector(jwks -> {
            final int index = ThreadLocalRandom.current().nextInt(jwks.size());
            return jwks.get(index);
        });

        return encoder;
    }

    @Bean
    OAuth2TokenCustomizer<JwtEncodingContext> jwtTokenCustomizer() {
        return context -> {
            final String clientId = context.getRegisteredClient().getClientId();
            context.getClaims().claim(MetaDataKeys.AZP.getValue(), clientId);
            if (OAuth2TokenType.ACCESS_TOKEN.equals(context.getTokenType())) {
                if (AuthorizationGrantType.AUTHORIZATION_CODE.equals(context.getAuthorizationGrantType())) {
                    final ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
                    final HttpServletRequest request = attributes.getRequest();
                    final Cookie existingCookie = WebUtils.getCookie(request, FINGERPRINT_COOKIE);
                    String fingerprint = existingCookie == null ? null : existingCookie.getValue();
                    if (StringUtils.isBlank(fingerprint)) {
                        final byte[] secret = new byte[32];
                        RANDOM.nextBytes(secret);
                        fingerprint = Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
                        final ResponseCookie cookie = ResponseCookie.from(FINGERPRINT_COOKIE, fingerprint)
                                                                    .httpOnly(true)
                                                                    .secure(true)
                                                                    .sameSite("Lax")
                                                                    .path("/")
                                                                    .build();
                        attributes.getResponse().addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
                    }
                    context.getClaims().claim(FINGERPRINT_CLAIM, TokenHasher.hmacRaw(fingerprint));
                }
                final Authentication principal = context.getPrincipal();
                if (principal != null && principal.getAuthorities() != null && !principal.getAuthorities().isEmpty()) {
                    context.getClaims().claim("authorities",
                                              principal.getAuthorities()
                                                       .stream()
                                                       .map(grantedAuthority -> grantedAuthority.getAuthority().toUpperCase())
                                                       .distinct()
                                                       .toList());
                }
            }
        };
    }

}

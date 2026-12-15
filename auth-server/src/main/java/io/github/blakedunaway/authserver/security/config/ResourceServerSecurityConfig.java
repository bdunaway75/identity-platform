package io.github.blakedunaway.authserver.security.config;

import io.github.blakedunaway.authserver.business.model.user.PlatformUser;
import io.github.blakedunaway.authserver.business.model.enums.MetaDataKeys;
import io.github.blakedunaway.authserver.business.service.UserService;
import io.github.blakedunaway.authserver.security.token.PlatformUserJwtAuthenticationToken;
import io.github.blakedunaway.authserver.security.token.TokenHasher;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import io.github.blakedunaway.billing.service.StripeService;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.util.WebUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static io.github.blakedunaway.authserver.util.AuthenticationUtility.FINGERPRINT_COOKIE;
import static io.github.blakedunaway.authserver.util.AuthenticationUtility.FINGERPRINT_CLAIM;

@Configuration
public class ResourceServerSecurityConfig {

    @Value("${auth-server.frontend.client-id}")
    private String platformClientId;

    /*Chain for the servers API*/
    @Order(2)
    @Bean
    SecurityFilterChain resourceApi(final HttpSecurity http,
                                    @Qualifier("platformCorsConfiguration") final CorsConfiguration corsConfiguration,
                                    final JwtDecoder jwtDecoder,
                                    final UserService userService,
                                    final StripeService stripeService) throws Exception {
        http.securityMatcher("/platform/**")
            .authorizeHttpRequests(auth -> auth.requestMatchers(HttpMethod.OPTIONS, "/platform/**")
                                               .permitAll()
                                               .requestMatchers("/platform/subscription/checkout-return",
                                                                "/platform/subscription/portal-return",
                                                                "/platform/signUp",
                                                                "/platform/credentials-expired",
                                                                "/platform/subscription/subscription-events",
                                                                "/platform/subscription/billing-webhook")
                                               .permitAll()
                                               .anyRequest()
                                               .access((authentication, context) -> {
                                                   final Object authenticated = authentication.get();
                                                   if (!(authenticated instanceof final JwtAuthenticationToken jwtAuthenticationToken)) {
                                                       return new AuthorizationDecision(false);
                                                   }
                                                   final Jwt jwt = jwtAuthenticationToken.getToken();
                                                   final String azp = jwt.getClaimAsString(MetaDataKeys.AZP.getValue());
                                                   return new AuthorizationDecision(platformClientId.equalsIgnoreCase(azp));
                                               }))
            .cors(cors -> cors.configurationSource(request -> corsConfiguration))
            .csrf(AbstractHttpConfigurer::disable)
            .exceptionHandling(eh -> eh.authenticationEntryPoint(new BearerTokenAuthenticationEntryPoint()))
            .oauth2ResourceServer(oauth -> oauth.jwt(jwt -> jwt.decoder(jwtDecoder)
                                                               .jwtAuthenticationConverter(platformJwtAuthenticationConverter(userService, stripeService))))
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
        return http.build();
    }

    @Bean
    Converter<Jwt, AbstractAuthenticationToken> platformJwtAuthenticationConverter(final UserService userService,
                                                                                final StripeService stripeService) {
        final JwtGrantedAuthoritiesConverter scopeAuthoritiesConverter = new JwtGrantedAuthoritiesConverter();

        return jwt -> {
            final String fingerprint = jwt.getClaimAsString(FINGERPRINT_CLAIM);
            final ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
            final HttpServletRequest request = attributes.getRequest();
            final Cookie cookie = WebUtils.getCookie(request, FINGERPRINT_COOKIE);
            if (StringUtils.isBlank(fingerprint) || cookie == null || StringUtils.isBlank(cookie.getValue())) {
                throw new InvalidBearerTokenException("Fingerprint is missing.");
            }
            final String cookieHash = TokenHasher.hmacRaw(cookie.getValue());
            if (!MessageDigest.isEqual(fingerprint.getBytes(StandardCharsets.UTF_8), cookieHash.getBytes(StandardCharsets.UTF_8))) {
                throw new InvalidBearerTokenException("Fingerprint does not match.");
            }

            final UUID userId;
            try {
                userId = UUID.fromString(StringUtils.defaultString(jwt.getSubject()));
            } catch (final IllegalArgumentException invalidSubject) {
                throw new InvalidBearerTokenException("Invalid platform user ID.");
            }
            PlatformUser platformUser = userService.loadPlatformUserById(userId);
            if (platformUser == null) {
                throw new UsernameNotFoundException("Authenticated platform user could not be resolved.");
            }
            platformUser = stripeService.synchronizeSubscriptionIfStale(platformUser);

            final Set<GrantedAuthority> authorities = new HashSet<>(scopeAuthoritiesConverter.convert(jwt));
            final List<String> claimedAuthorities = jwt.getClaimAsStringList("authorities");
            if (claimedAuthorities != null) {
                claimedAuthorities.stream()
                                  .filter(StringUtils::isNotBlank)
                                  .map(String::toUpperCase)
                                  .map(SimpleGrantedAuthority::new)
                                  .forEach(authorities::add);
            }
            return new PlatformUserJwtAuthenticationToken(jwt, authorities, jwt.getSubject(), platformUser);
        };
    }

}

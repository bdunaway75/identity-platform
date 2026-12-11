package io.github.blakedunaway.authserver.security.config;

import io.github.blakedunaway.authserver.util.AuthenticationUtility;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.server.authorization.config.annotation.web.configurers.OAuth2AuthorizationServerConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.stereotype.Component;
import org.springframework.web.cors.CorsConfiguration;

@Slf4j
@Component
public class AuthorizationServerSecurityConfig {

    @Bean
    @Order(1)
    SecurityFilterChain asChain(final HttpSecurity http,
                                @Qualifier("authorizationServerCorsConfiguration") final CorsConfiguration corsConfiguration,
                                @Qualifier("platformCorsConfiguration") final CorsConfiguration platformCorsConfiguration) throws Exception {
        OAuth2AuthorizationServerConfigurer as = OAuth2AuthorizationServerConfigurer.authorizationServer();

        http.securityMatchers(matchers -> matchers.requestMatchers(as.getEndpointsMatcher())
                .requestMatchers(HttpMethod.OPTIONS, "/oauth2/**", "/.well-known/**"))
            .cors(cors -> cors.configurationSource(request ->
                    platformCorsConfiguration.checkOrigin(request.getHeader(HttpHeaders.ORIGIN)) != null
                    ? platformCorsConfiguration : corsConfiguration))
            .formLogin(form ->
                               form.loginPage("/platform/login")
                                   .loginProcessingUrl("/platform/login")
                                   .failureUrl(AuthenticationUtility.buildPlatformLoginErrorRedirect(String.valueOf(true)))
                                   .permitAll())
            .with(as, (server) -> {
                server.oidc(Customizer.withDefaults());
                server.authorizationEndpoint(authorization ->
                                                     authorization.errorResponseHandler((request, response, exception) -> {
                                                         log.error("OAuth authorization endpoint failed.", exception);
                                                         response.sendRedirect(AuthenticationUtility.buildOAuthErrorPath(String.valueOf(response.getStatus()),
                                                                                                                        exception.getMessage()));
                                                     })
                );

            })
            .authorizeHttpRequests(auth -> auth.anyRequest().authenticated());
        return http.build();
    }

}

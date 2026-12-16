package io.github.blakedunaway.authserver.security.config;

import io.github.blakedunaway.authserver.business.service.PlatformOidcUserService;
import io.github.blakedunaway.authserver.security.exception.PlatformProviderMismatchException;
import io.github.blakedunaway.authserver.security.session.AuthSessionHandler;
import io.github.blakedunaway.authserver.util.AuthenticationUtility;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.server.authorization.config.annotation.web.configurers.OAuth2AuthorizationServerConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.cors.CorsConfiguration;

@Slf4j
@Component
public class AuthorizationServerSecurityConfig {

    @Bean
    @Order(1)
    SecurityFilterChain asChain(final HttpSecurity http,
                                final DaoAuthenticationProvider platformAuthenticationProvider,
                                final AuthenticationSuccessHandler successHandler,
                                final AuthenticationFailureHandler failureHandler,
                                @Qualifier("authorizationServerCorsConfiguration") final CorsConfiguration corsConfiguration,
                                @Qualifier("platformCorsConfiguration") final CorsConfiguration platformCorsConfiguration) throws Exception {
        OAuth2AuthorizationServerConfigurer as = OAuth2AuthorizationServerConfigurer.authorizationServer();

        http.securityMatchers(matchers -> matchers.requestMatchers(as.getEndpointsMatcher())
                                                  .requestMatchers("/platform/login", "/platform/forgot-password", "/platform/reset-password")
                                                  .requestMatchers(HttpMethod.OPTIONS, "/oauth2/**", "/.well-known/**"))
            .cors(cors -> cors.configurationSource(request ->
                                                           platformCorsConfiguration.checkOrigin(request.getHeader(HttpHeaders.ORIGIN)) != null
                                                           ? platformCorsConfiguration : corsConfiguration))
            .authenticationProvider(platformAuthenticationProvider)
            .formLogin(form -> form.loginPage("/login")
                                   .loginProcessingUrl("/platform/login")
                                   .usernameParameter("email")
                                   .successHandler(successHandler)
                                   .failureHandler(failureHandler)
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
            .authorizeHttpRequests(auth ->
                                           auth.requestMatchers(HttpMethod.GET, "/platform/login")
                                               .permitAll()
                                               .requestMatchers("/platform/forgot-password", "/platform/reset-password")
                                               .permitAll()
                                               .anyRequest()
                                               .authenticated());
        return http.build();
    }

    @Bean
    @Order(3)
    SecurityFilterChain googleLogin(final HttpSecurity http,
                                    final PlatformOidcUserService platformOidcUserService,
                                    final AuthSessionHandler sessions) throws Exception {
        http.securityMatcher("/oauth2/authorization/google", "/oauth2/callback/google")
            .oauth2Login(login -> login.loginPage("/platform/login")
                                       .redirectionEndpoint(endpoint -> endpoint.baseUri("/oauth2/callback/*"))
                                       .userInfoEndpoint(endpoint -> endpoint.oidcUserService(platformOidcUserService))
                                       .successHandler((request, response, google) -> {
                                           // Only the local principal belongs in the platform session and authorization cache.
                                           sessions.successfulAuthentication(request,
                                                                             response,
                                                                             UsernamePasswordAuthenticationToken.authenticated(google.getName(),
                                                                                                                               null,
                                                                                                                               google.getAuthorities()));
                                       })
                                       .failureHandler((request, response, failure) -> {
                                           final String message = failure instanceof PlatformProviderMismatchException
                                                                  ? failure.getMessage()
                                                                  : "Sign-in failed. Please try again.";
                                           response.sendRedirect(AuthenticationUtility.buildPlatformLoginErrorRedirect(message));
                                       }));
        return http.build();
    }

}

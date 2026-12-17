package io.github.blakedunaway.authserver.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.SignedJWT;
import com.stripe.StripeClient;
import io.github.blakedunaway.authserver.business.api.dto.request.RegisteredClientRequest;
import io.github.blakedunaway.authserver.business.model.enums.PlatformUserProvider;
import io.github.blakedunaway.authserver.business.model.Authority;
import io.github.blakedunaway.authserver.business.model.RegisteredClientModel;
import io.github.blakedunaway.authserver.business.model.enums.MetaDataKeys;
import io.github.blakedunaway.authserver.business.model.enums.SigningKeyStatus;
import io.github.blakedunaway.authserver.business.model.user.ClientUser;
import io.github.blakedunaway.authserver.business.model.user.ExternalPlatformUser;
import io.github.blakedunaway.authserver.business.model.user.PlatformUser;
import io.github.blakedunaway.authserver.business.model.user.PlatformUserTier;
import io.github.blakedunaway.authserver.business.service.EmailService;
import io.github.blakedunaway.authserver.business.service.SigningKeyStore;
import io.github.blakedunaway.authserver.business.service.UserService;
import io.github.blakedunaway.authserver.config.redis.RedisStore;
import io.github.blakedunaway.authserver.integration.entity.PlatformUserTierEntity;
import io.github.blakedunaway.authserver.integration.entity.RegisteredClientEntity;
import io.github.blakedunaway.authserver.integration.entity.RegisteredClientScopeEntity;
import io.github.blakedunaway.authserver.integration.repository.gateway.SigningKeyRepository;
import io.github.blakedunaway.authserver.integration.repository.jpa.PlatformUserJpaRepository;
import io.github.blakedunaway.authserver.integration.repository.jpa.PlatformUserTierJpaRepository;
import io.github.blakedunaway.authserver.integration.repository.jpa.RegisterClientJpaRepository;
import io.github.blakedunaway.authserver.integration.repository.jpa.RegisteredClientScopeJpaRepository;
import io.github.blakedunaway.authserver.mapper.RegisteredClientMapper;
import io.github.blakedunaway.authserver.mapper.TokenSettingsMapper;
import io.github.blakedunaway.authserver.security.token.TokenHasher;
import io.github.blakedunaway.billing.service.StripeService;
import io.github.blakedunaway.config.Application;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.beans.factory.annotation.Qualifier;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import io.github.blakedunaway.authserver.business.service.PlatformOidcUserService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.endpoint.OAuth2AccessTokenResponse;
import org.springframework.security.oauth2.jwt.JwtDecoderFactory;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.scheduling.annotation.AsyncConfigurer;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.util.UriComponents;
import org.springframework.web.util.UriComponentsBuilder;

import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.interfaces.RSAPrivateKey;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest(classes = Application.class)
@AutoConfigureMockMvc
@Import(SecurityFlowIntegrationTest.SynchronousTasks.class)
public class SecurityFlowIntegrationTest {

    static class SynchronousTasks implements AsyncConfigurer {
        @Override
        public SyncTaskExecutor getAsyncExecutor() {
            return new SyncTaskExecutor();
        }
    }

    @Test
    void platformFrontendCanSendCredentialsToTokenEndpoint() throws Exception {
        mockMvc.perform(options("/oauth2/token")
                .header("Origin", "http://localhost:9999/frontend")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:9999/frontend"))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
    }

    @Test
    void otherClientOriginsRetainNonCredentialedTokenAccess() throws Exception {
        mockMvc.perform(options("/oauth2/token")
                .header("Origin", "https://another-client.example")
                .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "https://another-client.example"))
                .andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));
    }

    private static final String PLATFORM_CLIENT_ID = "identity-platform";
    private static final String FRONTEND_CLIENT_ID = "test-frontend-client";
    private static final ObjectMapper JSON_OBJECT_MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserService userService;

    @Autowired
    private RegisteredClientMapper registeredClientMapper;

    @Autowired
    private TokenSettingsMapper tokenSettingsMapper;

    @Autowired
    private RegisterClientJpaRepository registerClientJpaRepository;

    @Autowired
    private RegisteredClientScopeJpaRepository registeredClientScopeJpaRepository;

    @Autowired
    private PlatformUserTierJpaRepository platformUserTierJpaRepository;

    @Autowired
    private PlatformUserJpaRepository platformUserJpaRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired
    private SigningKeyStore signingKeyStore;

    @Autowired
    private SigningKeyRepository signingKeyRepository;

    @MockitoBean
    private RedisStore redisStore;

    @MockitoBean
    private RedisConnectionFactory redisConnectionFactory;

    @MockitoBean
    private ReactiveRedisConnectionFactory reactiveRedisConnectionFactory;

    @MockitoBean
    private StripeClient stripeClient;

    @MockitoBean
    private StripeService stripeService;

    @MockitoBean
    private EmailService emailService;

    @MockitoBean
    private OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> googleTokens;

    @MockitoBean
    private JwtDecoderFactory<ClientRegistration> googleDecoders;

    @Autowired
    @Qualifier("securityObjectMapper")
    private ObjectMapper securityMapper;

    @Autowired
    private PlatformOidcUserService oidcUsers;

    @Autowired
    private ClientRegistrationRepository registrations;

    private final Map<String, Object> redisValues = new HashMap<>();

    @Test
    @Transactional
    void signsWithOneOfTwoActiveRs256KeysWhenNoKeyIdIsRequested() {
        signingKeyStore.save(signingKeyStore.createSigningKey());
        final List<String> activeKeyIds = signingKeyRepository.findByStatus(SigningKeyStatus.ACTIVE)
                                                              .stream().map(key -> key.getKid()).toList();
        assertThat(activeKeyIds).hasSize(2);

        final Jwt token = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(SignatureAlgorithm.RS256).build(),
                JwtClaimsSet.builder().subject("multiple-active-keys").build()));

        assertThat((String) token.getHeaders().get("kid")).isIn(activeKeyIds);
        assertThat(jwtDecoder.decode(token.getTokenValue()).getSubject()).isEqualTo("multiple-active-keys");
    }

    @Test
    @Transactional
    void signingKeyRotationIsVisibleWithoutRebuildingEncoderOrDecoder() throws Exception {
        final Instant now = Instant.now();
        final JwtEncoderParameters parameters = JwtEncoderParameters.from(
                JwsHeader.with(SignatureAlgorithm.RS256).build(),
                JwtClaimsSet.builder().subject("key-rotation-test")
                            .issuedAt(now).expiresAt(now.plusSeconds(300)).build());
        final Jwt beforeRotation = jwtEncoder.encode(parameters);

        signingKeyStore.rotateSigningKeys();

        final Jwt afterRotation = jwtEncoder.encode(parameters);
        assertThat(afterRotation.getHeaders().get("kid"))
                .isNotEqualTo(beforeRotation.getHeaders().get("kid"));
        assertThat(jwtDecoder.decode(beforeRotation.getTokenValue()).getSubject())
                .isEqualTo("key-rotation-test");
        assertThat(jwtDecoder.decode(afterRotation.getTokenValue()).getSubject())
                .isEqualTo("key-rotation-test");

        final MvcResult response = mockMvc.perform(get("/oauth2/jwks"))
                                         .andExpect(status().isOk()).andReturn();
        final JsonNode publishedKeys = JSON_OBJECT_MAPPER.readTree(
                response.getResponse().getContentAsString()).get("keys");
        final Set<String> publishedKeyIds = new LinkedHashSet<>();
        for (final JsonNode key : publishedKeys) {
            publishedKeyIds.add(key.get("kid").asText());
            assertThat(key.has("d")).isFalse();
        }
        assertThat(publishedKeyIds).contains(
                (String) beforeRotation.getHeaders().get("kid"),
                (String) afterRotation.getHeaders().get("kid"));
    }

    @BeforeEach
    void setUpRedisStore() {
        when(stripeService.synchronizeSubscriptionIfStale(any(PlatformUser.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        redisValues.clear();
        when(redisStore.putIfAbsent(anyString(), any(), any())).thenAnswer(invocation ->
                redisValues.putIfAbsent(invocation.getArgument(0), invocation.getArgument(1)) == null);
        when(redisStore.removeIfEqual(anyString(), anyString())).thenCallRealMethod();
        when(redisStore.get(anyString())).thenAnswer(invocation -> redisValues.get(invocation.getArgument(0, String.class)));
        doAnswer(invocation -> {
            redisValues.put(invocation.getArgument(0, String.class), invocation.getArgument(1));
            return null;
        }).when(redisStore).put(anyString(), any(), any());
        doAnswer(invocation -> redisValues.remove(invocation.getArgument(0, String.class))).when(redisStore).consume(anyString());
        ensureFrontendClientExists();
        ensureBasicTierExists();
    }

    @Test
    void platformSignupReportsTheRegisteredProviderRegardlessOfEmailCase() throws Exception {
        final String internal = uniqueEmail("internal");
        final String external = uniqueEmail("external");
        savePlatformUser(internal, "Password123!");
        userService.getOrCreatePlatformUser(external, PlatformUserProvider.GOOGLE, UUID.randomUUID().toString(), "Alex", "Taylor");

        for (final String email : List.of(internal, external)) {
            mockMvc.perform(post("/platform/signUp").with(csrf())
                    .param("firstName", "Alex").param("lastName", "Taylor")
                    .param("email", email.toUpperCase(java.util.Locale.ROOT))
                    .param("password", "Password123!")
                    .param("confirmPassword", "Password123!"))
                   .andExpect(view().name("signUp"))
                   .andExpect(model().attributeHasFieldErrorCode("platformRegisterDto", "email",
                           email.equals(internal) ? "validation.email.duplicate" : "validation.email.provider"));
        }
    }

    @Test
    void platformSignupRequiresMatchingPasswordConfirmation() throws Exception {
        final String email = uniqueEmail("confirm-platform-password");
        for (final String confirmation : List.of("", "DifferentPassword123!")) {
            mockMvc.perform(post("/platform/signUp").with(csrf())
                    .param("firstName", "Alex").param("lastName", "Taylor")
                                    .param("email", email)
                                    .param("password", "Password123!")
                                    .param("confirmPassword", confirmation))
                   .andExpect(status().isOk())
                   .andExpect(view().name("signUp"))
                   .andExpect(model().attributeHasErrors("platformRegisterDto"));
            assertThat(redisValues).isEmpty();
        }

        mockMvc.perform(post("/platform/signUp").with(csrf())
                    .param("firstName", "Alex").param("lastName", "Taylor")
                                .param("email", email)
                                .param("password", "Password123!")
                                .param("confirmPassword", "Password123!"))
               .andExpect(status().is3xxRedirection())
               .andExpect(header().string("Location", org.hamcrest.Matchers.containsString("/two-factor/pending?")));
    }

    @Test
    void clientSignupRequiresMatchingPasswordConfirmation() throws Exception {
        final RegisteredClientFixture client = savePublicAuthorizationCodeClient(
                "https://example.com/callback", Set.of("openid"), true);
        final String email = uniqueEmail("confirm-client-password");
        for (final String confirmation : List.of("", "DifferentPassword123!")) {
            mockMvc.perform(post("/signUp").with(csrf())
                                    .param("clientId", client.registeredClient().getClientId())
                                    .param("email", email)
                                    .param("password", "Password123!")
                                    .param("confirmPassword", confirmation))
                   .andExpect(status().isOk())
                   .andExpect(view().name("signUp"))
                   .andExpect(model().attributeHasErrors("registerDto"));
            assertThat(redisValues).isEmpty();
        }

        mockMvc.perform(post("/signUp").with(csrf())
                                .param("clientId", client.registeredClient().getClientId())
                                .param("email", email)
                                .param("password", "Password123!")
                                .param("confirmPassword", "Password123!"))
               .andExpect(status().is3xxRedirection())
               .andExpect(header().string("Location", org.hamcrest.Matchers.containsString("/two-factor/pending?")));
    }

    @Test
    void platformEndpointRejectsMissingFingerprintCookie() throws Exception {
        final String email = uniqueEmail("fingerprint-check");
        savePlatformUser(email, "Password123!");
        mockMvc.perform(get("/platform/api/dashboard")
                .header("Authorization", bearerToken(userService.loadPlatformUserByEmail(email).getId().toString(), PLATFORM_CLIENT_ID, List.of("ROLE_PLATFORM_USER"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void platformEndpointRejectsMismatchedFingerprintCookie() throws Exception {
        final String email = uniqueEmail("fingerprint-check");
        savePlatformUser(email, "Password123!");
        mockMvc.perform(get("/platform/api/dashboard")
                .cookie(new Cookie("__Host-fingerprint", "another-browser-secret"))
                .header("Authorization", bearerToken(userService.loadPlatformUserByEmail(email).getId().toString(), PLATFORM_CLIENT_ID, List.of("ROLE_PLATFORM_USER"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void platformEndpointRejectsMissingFingerprintClaim() throws Exception {
        final String email = uniqueEmail("fingerprint-check");
        savePlatformUser(email, "Password123!");
        mockMvc.perform(get("/platform/api/dashboard")
                .cookie(new Cookie("__Host-fingerprint", "test-browser-secret"))
                .header("Authorization", bearerToken(userService.loadPlatformUserByEmail(email).getId().toString(), PLATFORM_CLIENT_ID, List.of("ROLE_PLATFORM_USER"), false)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void platformEndpointRequiresBearerToken() throws Exception {
        mockMvc.perform(get("/platform/api/dashboard"))
               .andExpect(status().isUnauthorized());
    }

    @Test
    void platformEndpointRejectsJwtIssuedForDifferentClient() throws Exception {
        final String email = uniqueEmail("platform-azp");
        savePlatformUser(email, "Password123!");

        mockMvc.perform(get("/platform/api/dashboard")
                                .cookie(new Cookie("__Host-fingerprint", "test-browser-secret")).header("Authorization", bearerToken(userService.loadPlatformUserByEmail(email).getId().toString(), "different-client", List.of("ROLE_PLATFORM_USER"))))
               .andExpect(status().isForbidden());
    }

    @Test
    void platformEndpointRejectsJwtWithoutPlatformRole() throws Exception {
        final String email = uniqueEmail("platform-no-role");
        savePlatformUser(email, "Password123!");

        mockMvc.perform(get("/platform/api/dashboard")
                                .cookie(new Cookie("__Host-fingerprint", "test-browser-secret")).header("Authorization", bearerToken(userService.loadPlatformUserByEmail(email).getId().toString(), PLATFORM_CLIENT_ID, List.of("ROLE_USER"))))
               .andExpect(status().isForbidden());
    }

    @Test
    void platformEndpointAllowsPlatformJwtWithPlatformRole() throws Exception {
        final String email = uniqueEmail("platform-ok");
        savePlatformUser(email, "Password123!");

        mockMvc.perform(get("/platform/api/dashboard")
                                .cookie(new Cookie("__Host-fingerprint", "test-browser-secret")).header("Authorization", bearerToken(userService.loadPlatformUserByEmail(email).getId().toString(), PLATFORM_CLIENT_ID, List.of("ROLE_PLATFORM_USER"))))
                .andExpect(status().isOk())
               .andExpect(jsonPath("$.tier.name").value("BASIC"));
    }

    @Test
    void clientManagementAcceptsBaseTier() throws Exception {
        final String email = uniqueEmail("platform-no-paid");
        savePlatformUser(email, "Password123!");
        userService.updatePlatformUserTier(userService.loadPlatformUserByEmail(email).getId(), resolvePlatformUserTier("FREE").getId());

        mockMvc.perform(post("/platform/api/users")
                                .cookie(new Cookie("__Host-fingerprint", "test-browser-secret")).header("Authorization", bearerToken(userService.loadPlatformUserByEmail(email).getId().toString(), PLATFORM_CLIENT_ID, List.of("ROLE_PLATFORM_USER")))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("[]"))
               .andExpect(status().isOk());
    }

    @Test
    void clientManagementAcceptsNonBaseTier() throws Exception {
        final String email = uniqueEmail("platform-paid-price");
        savePlatformUser(email, "Password123!");
        mockMvc.perform(post("/platform/api/users")
                        .cookie(new Cookie("__Host-fingerprint", "test-browser-secret")).header("Authorization", bearerToken(userService.loadPlatformUserByEmail(email).getId().toString(), PLATFORM_CLIENT_ID, List.of("ROLE_PLATFORM_USER")))
                        .contentType(MediaType.APPLICATION_JSON).content("[]"))
                .andExpect(status().isOk());
    }

    @Test
    void clientManagementAccessDoesNotDependOnBaseFlagOrPrice() throws Exception {
        final String email = uniqueEmail("platform-explicit-base");
        savePlatformUser(email, "Password123!");
        final PlatformUserTierEntity base = platformUserTierJpaRepository.saveAndFlush(new PlatformUserTierEntity(
                null, null, "Explicit base", 743, "Base tier with client allowance", 1, 100, 20, 20, true, null, true));
        userService.updatePlatformUserTier(userService.loadPlatformUserByEmail(email).getId(), base.getTierId());
        mockMvc.perform(post("/platform/api/users")
                        .cookie(new Cookie("__Host-fingerprint", "test-browser-secret")).header("Authorization", bearerToken(userService.loadPlatformUserByEmail(email).getId().toString(), PLATFORM_CLIENT_ID, List.of("ROLE_PLATFORM_USER")))
                        .contentType(MediaType.APPLICATION_JSON).content("[]"))
                .andExpect(status().isOk());
    }

    @Test
    void platformEndpointRejectsJwtForUnknownPlatformSubject() throws Exception {
        mockMvc.perform(get("/platform/api/dashboard")
                                .cookie(new Cookie("__Host-fingerprint", "test-browser-secret")).header("Authorization", bearerToken(UUID.randomUUID().toString(),
                                                                     PLATFORM_CLIENT_ID,
                                                                     List.of("ROLE_PLATFORM_USER"))))
               .andExpect(status().isUnauthorized());
    }

    @Test
    void platformEndpointRejectsJwtSignedWithUnknownKid() throws Exception {
        final String email = uniqueEmail("platform-unknown-kid");
        savePlatformUser(email, "Password123!");

        mockMvc.perform(get("/platform/api/dashboard")
                                .cookie(new Cookie("__Host-fingerprint", "test-browser-secret")).header("Authorization", forgedBearerToken(email,
                                                                           PLATFORM_CLIENT_ID,
                                                                           List.of("ROLE_PLATFORM_USER"),
                                                                           "unknown-kid-" + UUID.randomUUID(),
                                                                           generateRsaKeyPair())))
               .andExpect(status().isUnauthorized());
    }

    @Test
    void platformEndpointRejectsJwtSignedWithKnownKidButWrongPrivateKey() throws Exception {
        final String email = uniqueEmail("platform-wrong-signature");
        savePlatformUser(email, "Password123!");

        final String trustedKid = signingKeyRepository.findByStatus(SigningKeyStatus.ACTIVE)
                                                      .stream()
                                                      .findFirst()
                                                      .orElseThrow()
                                                      .getKid();

        mockMvc.perform(get("/platform/api/dashboard")
                                .cookie(new Cookie("__Host-fingerprint", "test-browser-secret")).header("Authorization", forgedBearerToken(email,
                                                                           PLATFORM_CLIENT_ID,
                                                                           List.of("ROLE_PLATFORM_USER"),
                                                                           trustedKid,
                                                                           generateRsaKeyPair())))
               .andExpect(status().isUnauthorized());
    }

    @Test
    @Transactional
    void googleLoginKeepsAccountsSeparateAndRespectsLocalLocks() {
        final String subject = UUID.randomUUID().toString();
        final String email = uniqueEmail("google");
        final PlatformUser first = userService.getOrCreatePlatformUser(email, PlatformUserProvider.GOOGLE, subject, "Alex", "Taylor");
        final PlatformUser other = userService.getOrCreatePlatformUser(uniqueEmail("other"),
                                                                       PlatformUserProvider.GOOGLE,
                                                                       UUID.randomUUID().toString(),
                                                                       "Alex",
                                                                       "Taylor");
        assertThat(other.getId()).isNotEqualTo(first.getId());
        assertThat(first).isInstanceOf(ExternalPlatformUser.class);
        final PlatformUser returning = userService.getOrCreatePlatformUser(email, PlatformUserProvider.GOOGLE, subject, "Alex", "Taylor");
        assertThat(returning).isInstanceOf(ExternalPlatformUser.class);
        assertThat(returning.getId()).isEqualTo(first.getId());
        final PlatformUser locked = PlatformUser.from(returning).locked(true).build();
        assertThat(locked).isInstanceOf(ExternalPlatformUser.class);
        userService.savePlatformUser(locked);

        final Instant now = Instant.now();
        final OidcUserRequest login = new OidcUserRequest(registrations.findByRegistrationId("google"),
                new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "access", now, now.plusSeconds(300)),
                new OidcIdToken("id-token", now, now.plusSeconds(300), Map.of("sub", subject, "email", email, "email_verified", true)));
        assertThatThrownBy(() -> oidcUsers.loadUser(login)).isInstanceOf(OAuth2AuthenticationException.class);
    }

    @Test
    void unknownPlatformEmailAndWrongPasswordReturnTheSameLoginError() throws Exception {
        final String email = uniqueEmail("platform-password");
        savePlatformUser(email, "Password123!");

        for (final String login : java.util.List.of(email, uniqueEmail("unknown"))) {
            final MockHttpSession session = new MockHttpSession();
            mockMvc.perform(post("/platform/login").session(session).with(csrf())
                    .param("email", login).param("password", "WrongPassword123!"))
                   .andExpect(status().is3xxRedirection())
                   .andExpect(header().string("Location", "/platform/login?error=We%20could%20not%20sign%20you%20in%20with%20those%20credentials.%20Please%20try%20again."));
            assertThat(session.getAttribute("SPRING_SECURITY_CONTEXT")).isNull();
        }
    }

    @Test
    void platformPasswordLoginRequiresCsrf() throws Exception {
        mockMvc.perform(post("/platform/login").param("email", "test@example.com").param("password", "Password123!"))
               .andExpect(status().isForbidden());
    }

    @Test
    void passwordLoginUsesThePlatformIdAsPrincipal() throws Exception {
        final String email = uniqueEmail("platform-id");
        savePlatformUser(email, "Password123!");
        final MockHttpSession session = new MockHttpSession();
        mockMvc.perform(get("/oauth2/authorize").session(session).accept(MediaType.TEXT_HTML)
                .queryParam("client_id", PLATFORM_CLIENT_ID).queryParam("response_type", "code")
                .queryParam("redirect_uri", "http://localhost:9001/callback").queryParam("scope", "openid")
                .queryParam("code_challenge", sha256Base64Url("platform-password-verifier-12345678901234567890"))
                .queryParam("code_challenge_method", "S256"))
               .andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/platform/login").session(session))
               .andExpect(status().isOk()).andExpect(view().name("login"))
               .andExpect(model().attribute("isPlatformFlow", true))
               .andExpect(model().attributeDoesNotExist("platformRegisterDto"));
        mockMvc.perform(post("/platform/login").session(session).with(csrf())
                .param("email", email).param("password", "Password123!"))
               .andExpect(status().is3xxRedirection())
               .andExpect(header().string("Location", org.hamcrest.Matchers.containsString("/oauth2/authorize?")));
        final SecurityContext context =
                (SecurityContext) session.getAttribute("SPRING_SECURITY_CONTEXT");
        final PlatformUser user = userService.loadPlatformUserByEmail(email);
        assertThat(user.getProvider()).isEqualTo(PlatformUserProvider.INTERNAL);
        assertThat(user).isExactlyInstanceOf(PlatformUser.class);
        assertThat(context.getAuthentication().getName()).isEqualTo(user.getId().toString());
    }

    @Test
    void platformSignupRequiresBothNames() throws Exception {
        mockMvc.perform(post("/platform/signUp").with(csrf()).param("email", uniqueEmail("missing-name"))
                                                .param("password", "Password123!").param("confirmPassword", "Password123!"))
               .andExpect(model().attributeHasFieldErrors("platformRegisterDto", "firstName", "lastName"));
        verifyNoInteractions(emailService);
    }

    @Test
    void accountChangesKeepTheSameUserAndRequireMatchingGoogleIdentity() throws Exception {
        final String email = uniqueEmail("settings");
        savePlatformUser(email, "Password123!");
        final UUID id = userService.loadPlatformUserByEmail(email).getId();
        final String bearer = bearerToken(id.toString(), PLATFORM_CLIENT_ID, List.of("ROLE_PLATFORM_USER"));
        final Cookie cookie = new Cookie("__Host-fingerprint", "test-browser-secret");
        final String profile = """
                {"firstName":"Ada", "lastName":"Lovelace"}
                """;
        mockMvc.perform(patch("/platform/api/account").cookie(cookie).header("Authorization", bearer)
                                                      .contentType(MediaType.APPLICATION_JSON).content(profile))
               .andExpect(status().isOk());
        mockMvc.perform(get("/platform/api/account").cookie(cookie).header("Authorization", bearer))
               .andExpect(jsonPath("$.firstName").value("Ada")).andExpect(jsonPath("$.lastName").value("Lovelace"))
               .andExpect(jsonPath("$.email").value(email)).andExpect(jsonPath("$.provider").value("INTERNAL"))
               .andExpect(jsonPath("$.passwordHash").doesNotExist());
        mockMvc.perform(get("/platform/api/dashboard").cookie(cookie).header("Authorization", bearer))
               .andExpect(jsonPath("$.firstName").value("Ada"));
        final String incorrectPassword = """
                {"provider":"GOOGLE","currentPassword":"wrong"}
                """;
        mockMvc.perform(post("/platform/api/account/sign-in").cookie(cookie).header("Authorization", bearer)
                                                             .contentType(MediaType.APPLICATION_JSON).content(incorrectPassword))
               .andExpect(status().isBadRequest());
        final String toGoogle = """
                {"provider":"GOOGLE","currentPassword":"Password123!"}
                """;
        final String subject = UUID.randomUUID().toString();
        final String wrong = uniqueEmail("other");
        assertThat(changeMethod(bearer, toGoogle, wrong, subject)).endsWith("/account?signIn=failed");
        assertThat(userService.loadPlatformUserByEmail(wrong)).isNull();
        assertThat(changeMethod(bearer, toGoogle, email, subject)).endsWith("/account?signIn=updated");
        final PlatformUser google = userService.loadPlatformUserByEmail(email);
        assertThat(google).isInstanceOf(ExternalPlatformUser.class);
        assertThat(google.getId()).isEqualTo(id);
        assertThat(google.getPasswordHash()).isNull();
        assertThat(google.getUserAttributes()).containsEntry("firstName", "Ada");
        final String toInternal = """
                {"provider":"INTERNAL","password":"NewPassword123!","confirmPassword":"NewPassword123!"}
                """;
        mockMvc.perform(post("/platform/api/account/sign-in").cookie(cookie).header("Authorization", bearer)
                                                             .contentType(MediaType.APPLICATION_JSON).content(toInternal))
               .andExpect(status().isNoContent());
        final PlatformUser internal = userService.loadPlatformUserByEmail(email);
        assertThat(internal.getId()).isEqualTo(id);
        assertThat(internal.getProvider()).isEqualTo(PlatformUserProvider.INTERNAL);
        assertThat(passwordEncoder.matches("NewPassword123!", internal.getPasswordHash())).isTrue();
        mockMvc.perform(post("/platform/api/account/sign-in").cookie(cookie).header("Authorization", bearer)
                                                             .contentType(MediaType.APPLICATION_JSON).content(toInternal))
               .andExpect(status().isBadRequest());
    }

    private String changeMethod(final String bearer, final String payload, final String email, final String subject) throws Exception {
        final MockHttpSession session = new MockHttpSession();
        final MvcResult start = mockMvc.perform(post("/platform/api/account/sign-in").session(session)
                                                                                     .cookie(new Cookie("__Host-fingerprint", "test-browser-secret"))
                                                                                     .header("Authorization", bearer)
                                                                                     .contentType(MediaType.APPLICATION_JSON)
                                                                                     .content(payload)).andExpect(status().isOk()).andReturn();
        final String url = JSON_OBJECT_MAPPER.readTree(start.getResponse().getContentAsString()).get("url").asText();
        return completeGoogleCallback(session, email, subject, url).getResponse().getRedirectedUrl();
    }

    private MvcResult googleCallback(final MockHttpSession session, final String email, final String subject) throws Exception {
        final MvcResult start = mockMvc.perform(get("/oauth2/authorization/google").session(session))
                                       .andExpect(status().is3xxRedirection()).andReturn();
        return completeGoogleCallback(session, email, subject, start.getResponse().getRedirectedUrl());
    }

    private MvcResult completeGoogleCallback(final MockHttpSession session, final String email, final String subject,
                                             final String url) throws Exception {
        final UriComponents google = UriComponentsBuilder.fromUriString(url).build(true);
        assertThat(google.getHost()).isEqualTo("accounts.google.com");
        assertThat(java.net.URLDecoder.decode(google.getQueryParams().getFirst("scope"), StandardCharsets.UTF_8).split(" "))
                .containsExactlyInAnyOrder("openid", "email", "profile");
        assertThat(java.net.URLDecoder.decode(google.getQueryParams().getFirst("redirect_uri"), StandardCharsets.UTF_8))
                .isEqualTo("http://localhost:8080/oauth2/callback/google");

        when(googleTokens.getTokenResponse(any())).thenReturn(OAuth2AccessTokenResponse.withToken("google-access")
                                                                                       .tokenType(OAuth2AccessToken.TokenType.BEARER)
                                                                                       .scopes(Set.of("openid", "email", "profile"))
                                                                                       .additionalParameters(Map.of("id_token", "google-id"))
                                                                                       .build());
        when(googleDecoders.createDecoder(any())).thenReturn(token -> Jwt.withTokenValue(token)
                                                                         .header("alg", "RS256")
                                                                         .subject(subject)
                                                                         .claim("email", email)
                                                                         .claim("email_verified", true)
                                                                         .claim("given_name", "Grace")
                                                                         .claim("family_name", "Hopper")
                                                                         .issuer("https://accounts.google.com")
                                                                         .audience(List.of("test-google"))
                                                                         .issuedAt(Instant.now())
                                                                         .expiresAt(Instant.now().plusSeconds(300))
                                                                         .claim("nonce", google.getQueryParams().getFirst("nonce"))
                                                                         .build());
        return mockMvc.perform(get("/oauth2/callback/google").session(session)
                                                             .param("code", "google-code").param("state", java.net.URLDecoder.decode(
                                      google.getQueryParams().getFirst("state"), StandardCharsets.UTF_8)))
                      .andExpect(status().is3xxRedirection()).andReturn();
    }

    @Test
    void googleCannotClaimAnInternalEmail() throws Exception {
        final String email = uniqueEmail("internal");
        savePlatformUser(email, "Password123!");
        final MockHttpSession session = new MockHttpSession();
        final MvcResult result = googleCallback(session, email.toUpperCase(java.util.Locale.ROOT), UUID.randomUUID().toString());
        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo(
                "/platform/login?error=This%20email%20is%20already%20registered.%20Sign%20in%20with%20email%20and%20password.");
        assertThat(session.getAttribute("SPRING_SECURITY_CONTEXT")).isNull();
        assertThat(userService.loadPlatformUserByEmail(email).getProvider()).isEqualTo(PlatformUserProvider.INTERNAL);
    }

    @Test
    void errorPagesUseTheConfiguredFrontendOriginForNavigation() throws Exception {
        for (final String path : List.of("/error", "/oauth-error")) {
            mockMvc.perform(get(path).param("error", "invalid_request").accept("text/html"))
                   .andExpect(model().attribute("frontendOrigin", "http://localhost:9999/frontend"));
        }
    }

    @Test
    void passwordResetIsSingleUseAndRejectsDuplicateRequests() throws Exception {
        final String email = uniqueEmail("reset");
        savePlatformUser(email, "Password123!");
        final String code = requestResetCode(email);
        verify(redisStore).putIfAbsent(anyString(), anyString(), eq(Duration.ofMinutes(5)));
        assertThat(redisValues).hasSize(1).doesNotContainValue(code);
        requestPasswordReset(email.toUpperCase(java.util.Locale.ROOT));
        verify(emailService).sendTemplateEmail(anyString(), anyString(), anyString(), any());
        mockMvc.perform(get("/platform/reset-password").param("code", code))
               .andExpect(view().name("reset-password")).andExpect(model().attribute("ttlMinutes", 5L));
        mockMvc.perform(post("/platform/reset-password").with(csrf()).param("code", code)
                .param("password", "NewPassword123!").param("confirmPassword", "Mismatch"))
               .andExpect(model().attributeHasErrors("credentials"));
        mockMvc.perform(post("/platform/reset-password").with(csrf()).param("code", code + "invalid")
                .param("password", "NewPassword123!").param("confirmPassword", "NewPassword123!"))
               .andExpect(model().attribute("invalidLink", true));
        mockMvc.perform(post("/platform/reset-password").with(csrf()).param("code", code)
                .param("password", "NewPassword123!").param("confirmPassword", "NewPassword123!"))
               .andExpect(status().is3xxRedirection()).andExpect(header().string("Location", org.hamcrest.Matchers.startsWith("/platform/login?message=")));
        assertThat(redisValues).isEmpty();
        assertThat(passwordEncoder.matches("NewPassword123!", userService.loadPlatformUserByEmail(email).getPasswordHash())).isTrue();
        mockMvc.perform(post("/platform/reset-password").with(csrf()).param("code", code)
                .param("password", "OtherPassword123!").param("confirmPassword", "OtherPassword123!"))
               .andExpect(model().attribute("invalidLink", true));
    }

    @Test
    void expiredResetLinksCannotChangePasswords() throws Exception {
        final String email = uniqueEmail("expired");
        savePlatformUser(email, "Password123!");
        final String code = requestResetCode(email);
        redisValues.clear();
        mockMvc.perform(get("/platform/reset-password").param("code", code))
               .andExpect(model().attribute("invalidLink", true));
        mockMvc.perform(post("/platform/reset-password").with(csrf()).param("code", code)
                .param("password", "NewPassword123!").param("confirmPassword", "NewPassword123!"))
               .andExpect(model().attribute("invalidLink", true));
        assertThat(passwordEncoder.matches("Password123!", userService.loadPlatformUserByEmail(email).getPasswordHash())).isTrue();
        requestPasswordReset(email);
    }

    @Test
    void passwordResetShowsTheSameConfirmationForExternalAndUnknownEmailsWithoutSendingMail() throws Exception {
        final String email = uniqueEmail("external");
        userService.getOrCreatePlatformUser(email, PlatformUserProvider.GOOGLE, UUID.randomUUID().toString(), "Alex", "Taylor");
        requestPasswordReset(email);
        requestPasswordReset(uniqueEmail("unknown"));
        verifyNoInteractions(emailService);
        assertThat(redisValues).isEmpty();
    }

    private void requestPasswordReset(final String email) throws Exception {
        mockMvc.perform(post("/platform/forgot-password").with(csrf()).param("email", email))
               .andExpect(status().isOk())
               .andExpect(view().name("forgot-password"))
               .andExpect(model().attribute("requested", true))
               .andExpect(model().attribute("ttlMinutes", 5L))
               .andExpect(model().attributeDoesNotExist("provider", "accountNotFound", "pending"));
    }

    private String requestResetCode(final String email) throws Exception {
        requestPasswordReset(email);
        final ArgumentCaptor<Map<String, Object>> data = ArgumentCaptor.captor();
        verify(emailService).sendTemplateEmail(eq(email), anyString(), eq("password-reset-email.ftlh"), data.capture());
        assertThat(data.getValue().get("ttlMinutes")).isEqualTo(5L);
        final String url = (String) data.getValue().get("resetUrl");
        assertThat(url).startsWith("http://localhost:8080/platform/reset-password?code=");
        return UriComponentsBuilder.fromUriString(url).build().getQueryParams().getFirst("code");
    }

    @Test
    void passwordLoginDirectsExternalUsersToTheirProvider() throws Exception {
        final String email = uniqueEmail("external");
        userService.getOrCreatePlatformUser(email, PlatformUserProvider.GOOGLE, UUID.randomUUID().toString(), "Alex", "Taylor");
        final MockHttpSession session = new MockHttpSession();
        final MvcResult result = mockMvc.perform(post("/platform/login").session(session).with(csrf())
                .param("email", email).param("password", "Password123!"))
               .andExpect(status().is3xxRedirection())
               .andExpect(header().string("Location", "/platform/login?error=This%20email%20is%20already%20registered.%20Sign%20in%20with%20Google."))
               .andReturn();
        mockMvc.perform(get(java.net.URI.create(result.getResponse().getRedirectedUrl())).session(session).accept("text/html"))
               .andExpect(status().isOk())
               .andExpect(view().name("login"))
               .andExpect(model().attribute("isPlatformFlow", true));
        assertThat(session.getAttribute("SPRING_SECURITY_CONTEXT")).isNull();
    }

    @Test
    void googleRequiresTheRegisteredSubjectAndEmailTogether() throws Exception {
        final String email = uniqueEmail("external");
        final String subject = UUID.randomUUID().toString();
        userService.getOrCreatePlatformUser(email, PlatformUserProvider.GOOGLE, subject, "Alex", "Taylor");
        final MockHttpSession session = new MockHttpSession();
        final MvcResult result = googleCallback(session, email, UUID.randomUUID().toString());
        assertThat(result.getResponse().getRedirectedUrl()).startsWith("/platform/login?error=");
        assertThat(session.getAttribute("SPRING_SECURITY_CONTEXT")).isNull();
        final String otherEmail = uniqueEmail("different");
        assertThatThrownBy(() -> userService.getOrCreatePlatformUser(otherEmail, PlatformUserProvider.GOOGLE, subject, "Alex", "Taylor"))
                .isInstanceOf(org.springframework.security.authentication.BadCredentialsException.class);
        assertThat(userService.loadPlatformUserByEmail(otherEmail)).isNull();
        assertThat(userService.loadPlatformUserByEmail(email)).isInstanceOfSatisfying(ExternalPlatformUser.class,
                external -> assertThat(external.getProviderUserId()).isEqualTo(subject));
    }

    @Test
    void oidcRequiresVerifiedEmailBeforeCreatingAnAccount() {
        final Instant now = Instant.now();
        final String email = uniqueEmail("unverified");
        final String subject = UUID.randomUUID().toString();
        for (final Map<String, Object> claims : List.of(Map.<String, Object>of("sub", subject),
                Map.<String, Object>of("sub", subject, "email", email, "email_verified", false))) {
            final OidcUserRequest login = new OidcUserRequest(registrations.findByRegistrationId("google"),
                    new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "access", now, now.plusSeconds(300)),
                    new OidcIdToken("id-token", now, now.plusSeconds(300), claims));
            assertThatThrownBy(() -> oidcUsers.loadUser(login)).isInstanceOf(OAuth2AuthenticationException.class);
        }
        assertThat(userService.loadPlatformUserByEmail(email)).isNull();
    }

    @Test
    void googleLoginResumesPlatformAuthorizationAndIssuesLocalTokens() throws Exception {
        final String verifier = "platform-verifier-12345678901234567890123456789012345678901234567890";
        final String redirect = "http://localhost:9001/callback";
        final String subject = UUID.randomUUID().toString();
        final MockHttpSession session = new MockHttpSession();
        mockMvc.perform(get("/oauth2/authorize").session(session).accept(MediaType.TEXT_HTML)
                .queryParam("client_id", PLATFORM_CLIENT_ID).queryParam("response_type", "code")
                .queryParam("redirect_uri", redirect).queryParam("scope", "openid")
                .queryParam("code_challenge", sha256Base64Url(verifier)).queryParam("code_challenge_method", "S256"))
               .andExpect(status().is3xxRedirection());

        final String email = uniqueEmail("google");
        final MvcResult callback = googleCallback(session, email, subject);
        final String resume = callback.getResponse().getRedirectedUrl();
        assertThat(resume).contains("/oauth2/authorize?");
        final MvcResult authorized = mockMvc.perform(get(java.net.URI.create(resume)).session(session))
                                            .andExpect(status().is3xxRedirection()).andReturn();
        final GenericJackson2JsonRedisSerializer serializer =
                new GenericJackson2JsonRedisSerializer(securityMapper);
        redisValues.replaceAll((key, value) -> serializer.deserialize(serializer.serialize(value)));
        final String code = UriComponentsBuilder.fromUriString(authorized.getResponse().getRedirectedUrl())
                                                 .build().getQueryParams().getFirst("code");
        final MvcResult exchange = mockMvc.perform(post("/oauth2/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).param("grant_type", "authorization_code")
                .param("client_id", PLATFORM_CLIENT_ID).param("redirect_uri", redirect)
                .param("code_verifier", verifier).param("code", code))
                .andExpect(status().isOk()).andReturn();
        final String token = JSON_OBJECT_MAPPER.readTree(exchange.getResponse().getContentAsString()).get("access_token").asText();
        final PlatformUser user = userService.loadPlatformUserByEmail(email);
        assertThat(user.getProvider()).isEqualTo(PlatformUserProvider.GOOGLE);
        assertThat(user.getUserAttributes()).containsEntry("firstName", "Grace").containsEntry("lastName", "Hopper");
        assertThat(user).isInstanceOfSatisfying(ExternalPlatformUser.class,
                external -> assertThat(external.getProviderUserId()).isEqualTo(subject));
        assertThat(user.getEmail()).isEqualTo(email);
        assertThat(user.getPasswordHash()).isNull();
        assertThat(user.getTier().isBaseTier()).isTrue();
        assertThat(jwtDecoder.decode(token).getSubject()).isEqualTo(user.getId().toString());
        mockMvc.perform(get("/platform/api/dashboard").header("Authorization", "Bearer " + token)
                .cookie(exchange.getResponse().getCookie("__Host-fingerprint"))).andExpect(status().isOk());
    }

    @Test
    void platformClientAuthorizationRoutesToPlatformLogin() throws Exception {
        final String redirectUri = "http://localhost:9001/callback";

        final String codeVerifier = "platform-verifier-12345678901234567890123456789012345678901234567890";
        final String codeChallenge = sha256Base64Url(codeVerifier);
        final MultiValueMap<String, String> authorizeParams = new LinkedMultiValueMap<>();
        authorizeParams.add("response_type", "code");
        authorizeParams.add("client_id", PLATFORM_CLIENT_ID);
        authorizeParams.add("redirect_uri", redirectUri);
        authorizeParams.add("scope", "openid");
        authorizeParams.add("state", "platform-state");
        authorizeParams.add("code_challenge", codeChallenge);
        authorizeParams.add("code_challenge_method", "S256");

        final MvcResult authorizeRedirect = mockMvc.perform(get(
                                                            UriComponentsBuilder.fromPath("/oauth2/authorize")
                                                                                .queryParams(authorizeParams)
                                                                                .build()
                                                                                .encode()
                                                                                .toUriString())
                                                            .accept(MediaType.TEXT_HTML))
                                                 .andExpect(status().is3xxRedirection())
                                                 .andExpect(header().string("Location", endsWith("/login")))
                                                 .andReturn();

        final MockHttpSession session = (MockHttpSession) authorizeRedirect.getRequest().getSession(false);

        mockMvc.perform(get("/login").session(session))
               .andExpect(status().is3xxRedirection())
               .andExpect(header().string("Location", endsWith("/platform/login")));
    }

    @Test
    void platformLoginWithExpiredCredentialsRedirectsToPasswordChange() throws Exception {
        final String email = uniqueEmail("platform-cred-expired");
        final String password = "Password123!";

        final PlatformUser platformUser = PlatformUser.from(email)
                                                      .email(email)
                                                      .passwordHash(passwordEncoder.encode(password))
                                                      .verified(true)
                                                      .createdAt(LocalDateTime.now())
                                                      .updatedAt(LocalDateTime.now())
                                                      .registeredClientIds(ids -> ids.clear())
                                                      .authorities(authorities -> authorities.add(Authority.from("ROLE_PLATFORM_USER")))
                                                      .tier(resolvePlatformUserTier("BASIC"))
                                                      .locked(false)
                                                      .expired(false)
                                                      .credentialsExpired(true)
                                                      .build();
        userService.savePlatformUser(platformUser);

        final MvcResult loginRedirect = mockMvc.perform(post("/platform/login").with(csrf())
                .param("email", email).param("password", password))
                .andExpect(status().is3xxRedirection()).andReturn();
        final UriComponents redirect = UriComponentsBuilder.fromUriString(loginRedirect.getResponse().getRedirectedUrl()).build();
        assertThat(redirect.getPath()).isEqualTo("/platform/credentials-expired");
        assertThat(redirect.getQueryParams().getFirst("email")).isEqualTo(email);
    }

    @Test
    void clientLoginWithExpiredCredentialsCanResetPasswordAndSignInAgain() throws Exception {
        final String redirectUri = "http://localhost:9301/callback";
        final String email = uniqueEmail("client-cred-expired");
        final String oldPassword = "Password123!";
        final String newPassword = "UpdatedPassword123!";
        final String codeVerifier = "expired-reset-verifier-1234567890123456789012345678901234567890123";

        final RegisteredClientFixture registeredClient =
                savePublicAuthorizationCodeClient(redirectUri, Set.of("read"), true);
        final String clientId = registeredClient.registeredClient().getClientId();

        final ClientUser clientUser = ClientUser.from(email)
                                                .email(email)
                                                .clientId(clientId)
                                                .passwordHash(passwordEncoder.encode(oldPassword))
                                                .verified(true)
                                                .createdAt(LocalDateTime.now())
                                                .updatedAt(LocalDateTime.now())
                                                .userAttributes(new HashMap<>())
                                                .authorities(authorities -> authorities.add(Authority.from("ROLE_USER")))
                                                .locked(false)
                                                .expired(false)
                                                .credentialsExpired(true)
                                                .build();
        userService.saveUser(clientUser);

        final MultiValueMap<String, String> authorizeParams = new LinkedMultiValueMap<>();
        authorizeParams.add("response_type", "code");
        authorizeParams.add("client_id", clientId);
        authorizeParams.add("redirect_uri", redirectUri);
        authorizeParams.add("scope", "read");
        authorizeParams.add("state", UUID.randomUUID().toString());
        authorizeParams.add(MetaDataKeys.CODE_CHALLENGE.getValue(), sha256Base64Url(codeVerifier));
        authorizeParams.add(MetaDataKeys.CODE_CHALLENGE_METHOD.getValue(), "S256");

        final MvcResult authorizeRedirect = mockMvc.perform(get(
                                                            UriComponentsBuilder.fromPath("/oauth2/authorize")
                                                                                .queryParams(authorizeParams)
                                                                                .build()
                                                                                .encode()
                                                                                .toUriString())
                                                            .accept(MediaType.TEXT_HTML))
                                                   .andExpect(status().is3xxRedirection())
                                                   .andExpect(header().string("Location", endsWith("/login")))
                                                   .andReturn();

        final MockHttpSession session = (MockHttpSession) authorizeRedirect.getRequest().getSession(false);

        final MvcResult loginRedirect = mockMvc.perform(post("/login")
                                                                .session(session)
                                                                .with(csrf())
                                                                .param("email", email)
                                                                .param("password", oldPassword)
                                                                .param("clientId", clientId))
                                               .andExpect(status().isOk())
                                               .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.view().name("login"))
                                               .andReturn();

        final org.springframework.validation.BindingResult errors = (org.springframework.validation.BindingResult)
                loginRedirect.getModelAndView().getModel().get("org.springframework.validation.BindingResult.registerDto");
        assertThat(errors.getGlobalError().getCode()).isEqualTo("validation.auth.credentialsExpired");

        final MvcResult passwordResetRedirect = mockMvc.perform(post("/credentials-expired")
                                                                        .with(csrf())
                                                                        .param("email", email)
                                                                        .param("clientId", clientId)
                                                                        .param("currentPassword", oldPassword)
                                                                        .param("newPassword", newPassword)
                                                                        .param("confirmPassword", newPassword))
                                                       .andExpect(status().is3xxRedirection())
                                                       .andReturn();

        final String loginRedirectLocation = passwordResetRedirect.getResponse().getHeader("Location");
        final UriComponents loginUri = UriComponentsBuilder.fromUriString(loginRedirectLocation)
                                                           .build();
        assertThat(loginUri.getPath()).isEqualTo("/login");
        assertThat(loginUri.getQueryParams().getFirst("client_id")).isEqualTo(clientId);
        assertThat(loginRedirectLocation)
                .contains("message=Password%20updated%20successfully.%20Please%20sign%20in%20with%20your%20new%20password.");

        final String authorizationCode = authorizeClientUserAndCaptureCode(
                clientId,
                redirectUri,
                email,
                newPassword,
                Set.of("read"),
                codeVerifier
        );

        assertThat(authorizationCode).isNotBlank();
    }

    @Test
    void publicClientAuthorizationCodePkceFlowSucceeds() throws Exception {
        final String redirectUri = "http://localhost:9101/callback";
        final String email = uniqueEmail("public-user");
        final String password = "Password123!";
        final String codeVerifier = "public-verifier-12345678901234567890123456789012345678901234567890";

        final RegisteredClientFixture registeredClient =
                savePublicAuthorizationCodeClient(redirectUri, Set.of("read"), true);
        final String clientId = registeredClient.registeredClient().getClientId();
        saveClientUser(email, password, clientId);

        final String authorizationCode = authorizeClientUserAndCaptureCode(
                clientId,
                redirectUri,
                email,
                password,
                Set.of("read"),
                codeVerifier
        );

        mockMvc.perform(post("/oauth2/token")
                                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                                .param(MetaDataKeys.GRANT_TYPE.getValue(), AuthorizationGrantType.AUTHORIZATION_CODE.getValue())
                                .param(MetaDataKeys.CODE.getValue(), authorizationCode)
                                .param(MetaDataKeys.REDIRECT_URI.getValue(), redirectUri)
                                .param(MetaDataKeys.CLIENT_ID.getValue(), clientId)
                                .param(MetaDataKeys.CODE_VERIFIER.getValue(), codeVerifier))
               .andExpect(status().isOk())
               .andExpect(jsonPath("$.access_token").exists())
               .andExpect(jsonPath("$.token_type").value("Bearer"));
    }

    @Test
    void confidentialClientAuthorizationCodeFlowSucceeds() throws Exception {
        final String redirectUri = "http://localhost:9201/callback";
        final String email = uniqueEmail("confidential-user");
        final String password = "Password123!";

        final RegisteredClientFixture registeredClient =
                saveConfidentialAuthorizationCodeClient(redirectUri, Set.of("read"));
        final String clientId = registeredClient.registeredClient().getClientId();
        final String clientSecret = registeredClient.rawClientSecret();
        saveClientUser(email, password, clientId);

        final String authorizationCode = authorizeClientUserAndCaptureCode(
                clientId,
                redirectUri,
                email,
                password,
                Set.of("read"),
                null
        );

        mockMvc.perform(post("/oauth2/token")
                                .with(httpBasic(clientId, clientSecret))
                                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                                .param(MetaDataKeys.GRANT_TYPE.getValue(), AuthorizationGrantType.AUTHORIZATION_CODE.getValue())
                                .param(MetaDataKeys.CODE.getValue(), authorizationCode)
                                .param(MetaDataKeys.REDIRECT_URI.getValue(), redirectUri))
               .andExpect(status().isOk())
               .andExpect(jsonPath("$.access_token").exists())
               .andExpect(jsonPath("$.token_type").value("Bearer"));
    }

    @Test
    void confidentialClientRefreshTokenCannotBeReusedWhenRotationEnabled() throws Exception {
        final String redirectUri = "http://localhost:9202/callback";
        final String email = uniqueEmail("refresh-rotation-user");
        final String password = "Password123!";

        final RegisteredClientFixture registeredClient =
                saveConfidentialAuthorizationCodeClientWithRefreshTokens(redirectUri, Set.of("read"), false);
        final String clientId = registeredClient.registeredClient().getClientId();
        final String clientSecret = registeredClient.rawClientSecret();
        saveClientUser(email, password, clientId);

        final String authorizationCode = authorizeClientUserAndCaptureCode(
                clientId,
                redirectUri,
                email,
                password,
                Set.of("read"),
                null
        );

        final MvcResult codeExchange = mockMvc.perform(post("/oauth2/token")
                                                               .with(httpBasic(clientId, clientSecret))
                                                               .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                                                               .param(MetaDataKeys.GRANT_TYPE.getValue(), AuthorizationGrantType.AUTHORIZATION_CODE.getValue())
                                                               .param(MetaDataKeys.CODE.getValue(), authorizationCode)
                                                               .param(MetaDataKeys.REDIRECT_URI.getValue(), redirectUri))
                                              .andExpect(status().isOk())
                                              .andExpect(jsonPath("$.access_token").exists())
                                              .andExpect(jsonPath("$.refresh_token").exists())
                                              .andReturn();

        final JsonNode codeExchangeJson = JSON_OBJECT_MAPPER.readTree(codeExchange.getResponse().getContentAsString());
        final String originalRefreshToken = codeExchangeJson.get("refresh_token").asText();
        assertThat(originalRefreshToken).isNotBlank();

        final MvcResult refreshExchange = mockMvc.perform(post("/oauth2/token")
                                                                  .with(httpBasic(clientId, clientSecret))
                                                                  .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                                                                  .param(MetaDataKeys.GRANT_TYPE.getValue(), AuthorizationGrantType.REFRESH_TOKEN.getValue())
                                                                  .param("refresh_token", originalRefreshToken))
                                                 .andExpect(status().isOk())
                                                 .andExpect(jsonPath("$.access_token").exists())
                                                 .andExpect(jsonPath("$.refresh_token").exists())
                                                 .andReturn();

        final JsonNode refreshExchangeJson = JSON_OBJECT_MAPPER.readTree(refreshExchange.getResponse().getContentAsString());
        final String rotatedRefreshToken = refreshExchangeJson.get("refresh_token").asText();
        assertThat(rotatedRefreshToken).isNotBlank();
        assertThat(rotatedRefreshToken).isNotEqualTo(originalRefreshToken);

        mockMvc.perform(post("/oauth2/token")
                                .with(httpBasic(clientId, clientSecret))
                                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                                .param(MetaDataKeys.GRANT_TYPE.getValue(), AuthorizationGrantType.REFRESH_TOKEN.getValue())
                                .param("refresh_token", originalRefreshToken))
               .andExpect(status().isBadRequest())
               .andExpect(jsonPath("$.error").value("invalid_grant"));
    }

    @Test
    void confidentialClientCredentialsFlowSucceeds() throws Exception {
        final RegisteredClientFixture registeredClient =
                saveConfidentialClientCredentialsClient(Set.of("service.read"));
        final String clientId = registeredClient.registeredClient().getClientId();
        final String clientSecret = registeredClient.rawClientSecret();

        mockMvc.perform(post("/oauth2/token")
                                .with(httpBasic(clientId, clientSecret))
                                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                                .param(MetaDataKeys.GRANT_TYPE.getValue(), AuthorizationGrantType.CLIENT_CREDENTIALS.getValue())
                                .param(MetaDataKeys.SCOPE.getValue(), "service.read"))
               .andExpect(status().isOk())
               .andExpect(jsonPath("$.access_token").exists())
               .andExpect(jsonPath("$.token_type").value("Bearer"));
    }

    private String authorizeClientUserAndCaptureCode(final String clientId,
                                                     final String redirectUri,
                                                     final String email,
                                                     final String password,
                                                     final Set<String> scopes,
                                                     final String codeVerifier) throws Exception {
        final String scope = String.join(" ", scopes);
        final MultiValueMap<String, String> authorizeParams = new LinkedMultiValueMap<>();
        authorizeParams.add("response_type", "code");
        authorizeParams.add("client_id", clientId);
        authorizeParams.add("redirect_uri", redirectUri);
        authorizeParams.add("scope", scope);
        authorizeParams.add("state", UUID.randomUUID().toString());
        if (codeVerifier != null) {
            authorizeParams.add(MetaDataKeys.CODE_CHALLENGE.getValue(), sha256Base64Url(codeVerifier));
            authorizeParams.add(MetaDataKeys.CODE_CHALLENGE_METHOD.getValue(), "S256");
        }

        final MvcResult authorizeRedirect = mockMvc.perform(get(
                                                            UriComponentsBuilder.fromPath("/oauth2/authorize")
                                                                                .queryParams(authorizeParams)
                                                                                .build()
                                                                                .encode()
                                                                                .toUriString())
                                                            .accept(MediaType.TEXT_HTML))
                                                   .andExpect(status().is3xxRedirection())
                                                   .andExpect(header().string("Location", endsWith("/login")))
                                                   .andReturn();

        final MockHttpSession session = (MockHttpSession) authorizeRedirect.getRequest().getSession(false);

        final MvcResult loginRedirect = mockMvc.perform(post("/login")
                                                                .session(session)
                                                                .with(csrf())
                                                                .param("email", email)
                                                                .param("password", password)
                                                                .param("clientId", clientId))
                                               .andExpect(status().is3xxRedirection())
                                               .andReturn();

        final UriComponents authorizeUri = UriComponentsBuilder.fromUriString(loginRedirect.getResponse().getHeader("Location"))
                                                               .build();

        final MvcResult callbackRedirect = mockMvc.perform(get(authorizeUri.getPath())
                                                                   .session(session)
                                                                   .queryParams(authorizeUri.getQueryParams()))
                                                  .andExpect(status().is3xxRedirection())
                                                  .andReturn();

        final UriComponents callbackUri = UriComponentsBuilder.fromUriString(callbackRedirect.getResponse().getHeader("Location"))
                                                             .build();
        return callbackUri.getQueryParams().getFirst(MetaDataKeys.CODE.getValue());
    }

    private RegisteredClientFixture savePublicAuthorizationCodeClient(final String redirectUri,
                                                                      final Set<String> scopes,
                                                                      final boolean requireProofKey) {
        return saveRegisteredClient(registeredClientRequest(
                uniqueClientId("public"),
                null,
                Set.of(ClientAuthenticationMethod.NONE),
                Set.of(AuthorizationGrantType.AUTHORIZATION_CODE),
                Set.of(redirectUri),
                scopes,
                requireProofKey
        ), null);
    }

    private RegisteredClientModel savePublicAuthorizationCodeClientWithExplicitClientId(final String clientId,
                                                                                        final String redirectUri,
                                                                                        final Set<String> scopes,
                                                                                        final boolean requireProofKey) {
        return saveRegisteredClient(registeredClientRequest(
                clientId,
                null,
                Set.of(ClientAuthenticationMethod.NONE),
                Set.of(AuthorizationGrantType.AUTHORIZATION_CODE),
                Set.of(redirectUri),
                scopes,
                requireProofKey
        ), null).registeredClient();
    }

    private RegisteredClientFixture saveConfidentialAuthorizationCodeClient(final String redirectUri,
                                                                            final Set<String> scopes) {
        final String rawClientSecret = "ConfidentialSecret123!";
        return saveRegisteredClient(registeredClientRequest(
                uniqueClientId("confidential-auth-code"),
                rawClientSecret,
                Set.of(ClientAuthenticationMethod.CLIENT_SECRET_BASIC),
                Set.of(AuthorizationGrantType.AUTHORIZATION_CODE),
                Set.of(redirectUri),
                scopes,
                false
        ), rawClientSecret);
    }

    private RegisteredClientFixture saveConfidentialAuthorizationCodeClientWithRefreshTokens(final String redirectUri,
                                                                                             final Set<String> scopes,
                                                                                             final boolean reuseRefreshTokens) {
        final String rawClientSecret = "RefreshSecret123!";
        return saveRegisteredClient(registeredClientRequest(
                uniqueClientId("confidential-refresh"),
                rawClientSecret,
                Set.of(ClientAuthenticationMethod.CLIENT_SECRET_BASIC),
                Set.of(AuthorizationGrantType.AUTHORIZATION_CODE, AuthorizationGrantType.REFRESH_TOKEN),
                Set.of(redirectUri),
                scopes,
                false,
                reuseRefreshTokens
        ), rawClientSecret);
    }

    private RegisteredClientFixture saveConfidentialClientCredentialsClient(final Set<String> scopes) {
        final String rawClientSecret = "ServiceSecret123!";
        return saveRegisteredClient(registeredClientRequest(
                uniqueClientId("service"),
                rawClientSecret,
                Set.of(ClientAuthenticationMethod.CLIENT_SECRET_BASIC),
                Set.of(AuthorizationGrantType.CLIENT_CREDENTIALS),
                Collections.emptySet(),
                scopes,
                false
        ), rawClientSecret);
    }

    private void saveClientUser(final String email,
                                final String rawPassword,
                                final String clientId) {
        final ClientUser clientUser = ClientUser.from(email)
                                                .email(email)
                                                .clientId(clientId)
                                                .passwordHash(passwordEncoder.encode(rawPassword))
                                                .verified(true)
                                                .createdAt(LocalDateTime.now())
                                                .updatedAt(LocalDateTime.now())
                                                .userAttributes(new HashMap<>())
                                                .authorities(authorities -> authorities.add(Authority.from("ROLE_USER")))
                                                .locked(false)
                                                .expired(false)
                                                .credentialsExpired(false)
                                                .build();
        userService.saveUser(clientUser);
    }

    private void savePlatformUser(final String email,
                                  final String rawPassword) {
        ensureFrontendClientExists();
        final PlatformUser platformUser = PlatformUser.from(email)
                                                      .email(email)
                                                      .passwordHash(passwordEncoder.encode(rawPassword))
                                                      .verified(true)
                                                      .createdAt(LocalDateTime.now())
                                                      .updatedAt(LocalDateTime.now())
                                                      .registeredClientIds(ids -> ids.clear())
                                                      .authorities(authorities -> authorities.add(Authority.from("ROLE_PLATFORM_USER")))
                                                      .tier(resolvePlatformUserTier("BASIC"))
                                                      .locked(false)
                                                      .expired(false)
                                                      .credentialsExpired(false)
                                                      .build();
        userService.savePlatformUser(platformUser);
    }

    private void ensureFrontendClientExists() {
        ensureClientExists(
                PLATFORM_CLIENT_ID,
                "http://localhost:9001/callback",
                Set.of("openid")
        );
        ensureClientExists(
                FRONTEND_CLIENT_ID,
                "http://localhost:9999/frontend/callback",
                Set.of("openid")
        );
    }

    private void ensureClientExists(final String clientId,
                                    final String redirectUri,
                                    final Set<String> scopes) {
        if (registerClientJpaRepository.findByClientId(clientId).isPresent()) {
            return;
        }
        saveRegisteredClient(registeredClientRequest(
                clientId,
                null,
                Set.of(ClientAuthenticationMethod.NONE),
                Set.of(AuthorizationGrantType.AUTHORIZATION_CODE),
                Set.of(redirectUri),
                scopes,
                true
        ), null);
    }

    private void ensureBasicTierExists() {
        if (platformUserTierJpaRepository.findByTierPrice(0).isEmpty()) {
            platformUserTierJpaRepository.saveAndFlush(new PlatformUserTierEntity(null, null, "FREE", 0, "Free tier", 1, 100, 20, 20, true, null, true));
        }
        if (platformUserTierJpaRepository.findByTierNameIgnoreCase("BASIC").isPresent()) {
            return;
        }

        platformUserTierJpaRepository.save(new PlatformUserTierEntity(
                null,
                null,
                "BASIC",
                15,
                "A starter production tier for smaller teams that need a few clients and enough room for regular user activity.",
                3,
                300,
                25,
                25, true, null
        , false));
    }

    private PlatformUserTier resolvePlatformUserTier(final String tierName) {
        final PlatformUserTierEntity tierEntity = platformUserTierJpaRepository.findByTierNameIgnoreCase(tierName)
                                                                               .orElseThrow();
        return PlatformUserTier.builder()
                               .id(tierEntity.getTierId())
                               .stripePriceId(tierEntity.getStripPriceId())
                               .name(tierEntity.getTierName())
                               .price(tierEntity.getTierPrice())
                               .baseTier(tierEntity.isBaseTier())
                               .description(tierEntity.getTierDescription())
                               .allowedNumberOfRegisteredClients(tierEntity.getAllowedNumberOfRegisteredClients())
                               .allowedNumberOfGlobalUsers(tierEntity.getAllowedNumberOfGlobalUsers())
                               .allowedNumberOfGlobalScopes(tierEntity.getAllowedNumberOfGlobalScopes())
                               .allowedNumberOfGlobalAuthorities(tierEntity.getAllowedNumberOfGlobalAuthorities())
                               .build();
    }

    private String bearerToken(final String subject, final String azp, final List<String> authorities) {
        return bearerToken(subject, azp, authorities, true);
    }

    private String bearerToken(final String subject, final String azp, final List<String> authorities, final boolean includeFingerprint) {
        final Instant issuedAt = Instant.now();
        final JwtClaimsSet claims = JwtClaimsSet.builder()
                                                .subject(subject)
                                                .issuedAt(issuedAt)
                                                .expiresAt(issuedAt.plus(15, ChronoUnit.MINUTES))
                                                .claim(MetaDataKeys.AZP.getValue(), azp)
                                                .claim("authorities", authorities)
                                                .claims(values -> {
                                                    if (includeFingerprint) values.put("fingerprint", TokenHasher.hmacRaw("test-browser-secret"));
                                                })
                                                .build();

        return "Bearer " + jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(SignatureAlgorithm.RS256).build(),
                claims
        )).getTokenValue();
    }

    private String forgedBearerToken(final String subject,
                                     final String azp,
                                     final List<String> authorities,
                                     final String kid,
                                     final KeyPair keyPair) throws Exception {
        final Instant issuedAt = Instant.now();
        final com.nimbusds.jwt.JWTClaimsSet claims = new com.nimbusds.jwt.JWTClaimsSet.Builder()
                .subject(subject)
                .issueTime(Date.from(issuedAt))
                .expirationTime(Date.from(issuedAt.plus(15, ChronoUnit.MINUTES)))
                .claim(MetaDataKeys.AZP.getValue(), azp)
                .claim("authorities", authorities)
                .build();

        final SignedJWT signedJwt = new SignedJWT(
                new com.nimbusds.jose.JWSHeader.Builder(JWSAlgorithm.RS256)
                        .type(JOSEObjectType.JWT)
                        .keyID(kid)
                        .build(),
                claims
        );
        signedJwt.sign(new RSASSASigner((RSAPrivateKey) keyPair.getPrivate()));
        return "Bearer " + signedJwt.serialize();
    }

    private KeyPair generateRsaKeyPair() throws Exception {
        final KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");
        keyPairGenerator.initialize(2048);
        return keyPairGenerator.generateKeyPair();
    }

    private String sha256Base64Url(final String value) throws Exception {
        final MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");
        final byte[] digest = messageDigest.digest(value.getBytes(StandardCharsets.US_ASCII));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
    }

    private String uniqueEmail(final String prefix) {
        return prefix + "-" + UUID.randomUUID() + "@example.com";
    }

    private String uniqueClientId(final String prefix) {
        return prefix + "-" + UUID.randomUUID();
    }

    private ClientSettings clientSettings(final boolean requireProofKey) {
        return ClientSettings.builder()
                             .requireProofKey(requireProofKey)
                             .requireAuthorizationConsent(false)
                             .build();
    }

    private RegisteredClientRequest registeredClientRequest(final String clientId,
                                                            final String clientSecret,
                                                            final Set<ClientAuthenticationMethod> authenticationMethods,
                                                            final Set<AuthorizationGrantType> grantTypes,
                                                            final Set<String> redirectUris,
                                                            final Set<String> scopes,
                                                            final boolean requireProofKey) {
        return registeredClientRequest(clientId,
                                       clientSecret,
                                       authenticationMethods,
                                       grantTypes,
                                       redirectUris,
                                       scopes,
                                       requireProofKey,
                                       true);
    }

    private RegisteredClientRequest registeredClientRequest(final String clientId,
                                                            final String clientSecret,
                                                            final Set<ClientAuthenticationMethod> authenticationMethods,
                                                            final Set<AuthorizationGrantType> grantTypes,
                                                            final Set<String> redirectUris,
                                                            final Set<String> scopes,
                                                            final boolean requireProofKey,
                                                            final boolean reuseRefreshTokens) {
        return RegisteredClientRequest.builder()
                                      .clientId(clientId)
                                      .clientIdIssuedAt(LocalDateTime.now())
                                      .clientSecret(clientSecret)
                                      .clientSecretExpiresAt(LocalDateTime.now().plusDays(30))
                                      .clientName(clientId)
                                      .clientAuthenticationMethods(authenticationMethods.stream()
                                                                                       .map(ClientAuthenticationMethod::getValue)
                                                                                       .collect(Collectors.toCollection(LinkedHashSet::new)))
                                      .authorizationGrantTypes(grantTypes.stream()
                                                                         .map(AuthorizationGrantType::getValue)
                                                                         .collect(Collectors.toCollection(LinkedHashSet::new)))
                                      .redirectUris(redirectUris)
                                      .postLogoutRedirectUris(Collections.emptySet())
                                      .scopes(scopes)
                                      .clientSettings(clientSettingsRequest(requireProofKey))
                                      .tokenSettings(tokenSettingsRequest(reuseRefreshTokens))
                                      .build();
    }

    private RegisteredClientFixture saveRegisteredClient(final RegisteredClientRequest registeredClientRequest,
                                                         final String rawClientSecret) {
        final boolean requireProofKey = Boolean.TRUE.equals(registeredClientRequest.getClientSettings()
                                                                                   .get("requireProofKey"));
        final RegisteredClientEntity entity = RegisteredClientEntity.create(
                null,
                registeredClientRequest.getClientId(),
                registeredClientRequest.getClientIdIssuedAt(),
                rawClientSecret == null ? null : passwordEncoder.encode(rawClientSecret),
                registeredClientRequest.getClientSecretExpiresAt(),
                registeredClientRequest.getClientName(),
                new HashMap<>(clientSettings(requireProofKey).getSettings()),
                tokenSettingsMapper.mapToTokenSettingsJson(registeredClientRequest.getTokenSettings())
        );
        registeredClientRequest.getClientAuthenticationMethods().forEach(entity::addClientAuthenticationMethod);
        registeredClientRequest.getAuthorizationGrantTypes().forEach(entity::addAuthorizationGrantType);
        registeredClientRequest.getRedirectUris().forEach(entity::addRedirectUri);
        registeredClientRequest.getPostLogoutRedirectUris().forEach(entity::addPostLogoutRedirectUri);
        entity.setScopes(resolveManagedScopes(registeredClientRequest.getScopes()));
        final RegisteredClientEntity savedEntity = registerClientJpaRepository.save(entity);
        return new RegisteredClientFixture(
                registeredClientMapper.registeredClientEntityToRegisteredClientModel(savedEntity),
                rawClientSecret
        );
    }

    private Set<RegisteredClientScopeEntity> resolveManagedScopes(final Set<String> scopes) {
        final Set<String> requestedScopes = scopes == null
                                            ? Collections.emptySet()
                                            : scopes.stream()
                                                    .filter(org.apache.commons.lang3.StringUtils::isNotBlank)
                                                    .map(String::trim)
                                                    .collect(Collectors.toCollection(LinkedHashSet::new));
        if (requestedScopes.isEmpty()) {
            return new LinkedHashSet<>();
        }

        final Set<RegisteredClientScopeEntity> attachedScopes =
                registeredClientScopeJpaRepository.findAllByScopeIn(requestedScopes);
        final Set<String> existingScopes = attachedScopes.stream()
                                                         .map(RegisteredClientScopeEntity::getScope)
                                                         .collect(Collectors.toSet());

        final Set<RegisteredClientScopeEntity> createdScopes = requestedScopes.stream()
                                                                              .filter(scope -> !existingScopes.contains(scope))
                                                                              .map(scope -> new RegisteredClientScopeEntity(null, scope))
                                                                              .collect(Collectors.toCollection(LinkedHashSet::new));
        if (!createdScopes.isEmpty()) {
            attachedScopes.addAll(registeredClientScopeJpaRepository.saveAll(createdScopes));
        }
        return new LinkedHashSet<>(attachedScopes);
    }

    private HashMap<String, Object> clientSettingsRequest(final boolean requireProofKey) {
        final HashMap<String, Object> clientSettings = new HashMap<>();
        clientSettings.put("requireProofKey", requireProofKey);
        clientSettings.put("requireAuthorizationConsent", false);
        return clientSettings;
    }

    private HashMap<String, Object> tokenSettingsRequest() {
        return tokenSettingsRequest(true);
    }

    private HashMap<String, Object> tokenSettingsRequest(final boolean reuseRefreshTokens) {
        final HashMap<String, Object> tokenSettings = new HashMap<>();
        tokenSettings.put("accessTokenTimeToLiveMinutes", 5);
        tokenSettings.put("refreshTokenTimeToLiveMinutes", 60);
        tokenSettings.put("authorizationCodeTimeToLiveMinutes", 5);
        tokenSettings.put("reuseRefreshTokens", reuseRefreshTokens);
        return tokenSettings;
    }

    private record RegisteredClientFixture(RegisteredClientModel registeredClient, String rawClientSecret) {
    }

}


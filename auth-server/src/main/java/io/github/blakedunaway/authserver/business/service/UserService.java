package io.github.blakedunaway.authserver.business.service;


import io.github.blakedunaway.authserver.business.api.dto.request.ClientUserRequest;
import io.github.blakedunaway.authserver.business.model.enums.PlatformUserProvider;
import io.github.blakedunaway.authserver.business.model.RegisteredClientModel;
import io.github.blakedunaway.authserver.business.model.user.ClientUser;
import io.github.blakedunaway.authserver.business.model.user.ExternalPlatformUser;
import io.github.blakedunaway.authserver.business.model.user.PlatformUser;
import io.github.blakedunaway.authserver.integration.repository.gateway.UserRepository;
import io.github.blakedunaway.authserver.integration.repository.implementation.PlatformUserRepository;
import io.github.blakedunaway.authserver.security.exception.PlatformProviderMismatchException;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@RequiredArgsConstructor
@Service
public class UserService implements UserDetailsService {

    private final UserRepository userRepository;

    private final PlatformUserRepository platformUserRepository;

    private final PlatformUserTierService tierService;

    private final RegisteredClientService registeredClientService;

    private final PasswordEncoder passwordEncoder;

    public ClientUser saveVerifiedClientUser(final String email, final String passwordHash, final String clientId) {
        Assert.hasText(email, "Email is required");
        Assert.hasText(passwordHash, "Password hash is required");
        Assert.hasText(clientId, "Client id is required");

        return saveUser(ClientUser.verified(email, passwordHash, clientId)
                                  .updatedAt(LocalDateTime.now())
                                  .createdAt(LocalDateTime.now())
                                  .build());
    }

    public PlatformUser saveVerifiedPlatformUser(final String email, final String passwordHash, final String firstName, final String lastName) {
        Assert.hasText(email, "Email is required");
        Assert.hasText(passwordHash, "Password hash is required");

        return platformUserRepository.save(PlatformUser.verified(email, passwordHash)
                                                       .userAttributes(Map.of("firstName", firstName, "lastName", lastName))
                                                       .updatedAt(LocalDateTime.now())
                                                       .createdAt(LocalDateTime.now())
                                                       .build()
                                                       .withDefaultTierIfMissing());
    }

    public PlatformUser getOrCreatePlatformUser(final String email,
                                                final PlatformUserProvider provider,
                                                final String providerUserId,
                                                final String firstName,
                                                final String lastName) {
        final PlatformUser user = loadPlatformUserByEmail(email);
        if (user != null) {
            requireProvider(user, provider);
            if (!(user instanceof ExternalPlatformUser external) || !providerUserId.equals(external.getProviderUserId())) {
                throw new BadCredentialsException("Provider user ID does not match the registered account");
            }
            return user;
        }

        if (platformUserRepository.existsByProviderAndProviderUserId(provider, providerUserId)) {
            throw new BadCredentialsException("Email does not match the registered account");
        }
        return platformUserRepository.save(ExternalPlatformUser.create(email,
                                                                       provider,
                                                                       providerUserId,
                                                                       tierService.resolveStarterTier(),
                                                                       StringUtils.trimToEmpty(firstName),
                                                                       StringUtils.trimToEmpty(lastName)));
    }

    private void requireProvider(final PlatformUser user, final PlatformUserProvider provider) {
        if (user.getProvider() != provider) {
            throw new PlatformProviderMismatchException(user.getProvider());
        }
    }

    public ClientUser saveUser(final ClientUser clientUser) {
        Assert.notNull(clientUser, "ClientUser cannot be null");
        Assert.notNull(clientUser.getPasswordHash(), "Password hash cannot be null");
        Assert.isTrue(clientUser.getPasswordHash().startsWith("$argon2"), "Password has not been hashed");
        return userRepository.save(clientUser);
    }

    public PlatformUser savePlatformUser(final PlatformUser platformUser) {
        return savePlatformUser(platformUser, true);
    }

    public void updatePlatformUserTier(final UUID userId, final UUID tierId) {
        Assert.notNull(userId, "UserId cannot be null");
        Assert.notNull(tierId, "TierId cannot be null");
        if (!platformUserRepository.updateTier(userId, tierId)) {
            throw new UsernameNotFoundException("Platform user not found: " + userId);
        }
    }

    public void markSubscriptionSynchronized(final UUID userId) {
        Assert.notNull(userId, "UserId cannot be null");
        if (!platformUserRepository.markSubscriptionSynchronized(userId, Instant.now())) {
            throw new UsernameNotFoundException("Platform user not found: " + userId);
        }
    }

    // Retain existing data while a payment failure is being resolved.
    public PlatformUser savePlatformUserForPaymentRecovery(final PlatformUser platformUser) {
        return savePlatformUser(platformUser, false);
    }

    private PlatformUser savePlatformUser(final PlatformUser platformUser, final boolean enforceTierCompliance) {
        Assert.notNull(platformUser, "PlatformUser cannot be null");
        final PlatformUser resolvedPlatformUser = platformUser.withDefaultTierIfMissing();
        if (enforceTierCompliance) {
            resolvedPlatformUser.validateTierCompliance(registeredClientService.findRegisteredClientsByIds(platformUser.getRegisteredClientIds()));
        }
        return platformUserRepository.save(resolvedPlatformUser);
    }

    public UserDetails loadUserDetailsByEmailAndClientId(final String clientId, final String email) throws UsernameNotFoundException {
        Assert.notNull(email, "Email cannot be null");
        Assert.notNull(clientId, "ClientId cannot be null");
        return userRepository.findByClient_IdAndEmail(clientId, email).map(ClientUser::toSpring).orElse(null);
    }

    public boolean existsClientIdAndEmail(final String clientId, final String email) {
        Assert.notNull(email, "Email cannot be null");
        Assert.notNull(clientId, "ClientId cannot be null");
        return userRepository.existsByClientIdAndEmail(clientId, email);
    }

    public PlatformUserProvider findPlatformUserProviderByEmail(final String email) {
        return platformUserRepository.findProviderByEmail(email);
    }

    public PlatformUser loadPlatformUserByEmail(final String email) throws UsernameNotFoundException {
        Assert.notNull(email, "Email cannot be null");
        return platformUserRepository.findByEmail(email).orElse(null);
    }

    public boolean updateExpiredPlatformUserPassword(final String email,
                                                     final String currentPassword,
                                                     final String newPassword) {
        if (StringUtils.isBlank(email) || StringUtils.isBlank(currentPassword) || StringUtils.isBlank(newPassword)) {
            return false;
        }

        final PlatformUser existingPlatformUser = loadPlatformUserByEmail(email);
        if (existingPlatformUser == null || existingPlatformUser.getProvider() != PlatformUserProvider.INTERNAL
            || !passwordEncoder.matches(currentPassword, existingPlatformUser.getPasswordHash())) {
            return false;
        }

        final PlatformUser updatedPlatformUser = existingPlatformUser.resetPassword(passwordEncoder.encode(newPassword));
        savePlatformUser(updatedPlatformUser);
        return true;
    }

    public boolean updateExpiredClientUserPassword(final String clientId,
                                                   final String email,
                                                   final String currentPassword,
                                                   final String newPassword) {
        if (StringUtils.isBlank(email) || StringUtils.isBlank(currentPassword) || StringUtils.isBlank(newPassword)) {
            return false;
        }

        final ClientUser existingClientUser = userRepository.findByClient_IdAndEmail(clientId, email).orElse(null);
        if (existingClientUser == null || !passwordEncoder.matches(currentPassword, existingClientUser.getPasswordHash())) {
            return false;
        }

        final ClientUser updatedClientUser = existingClientUser.resetPassword(passwordEncoder.encode(newPassword));
        saveUser(updatedClientUser);
        return true;
    }

    public Set<UUID> filterOwnedRegisteredClientIds(final PlatformUser platformUser, final Set<UUID> requestedIds) {
        Assert.notNull(platformUser, "PlatformUser cannot be null");
        return platformUser.filterOwnedRegisteredClientIds(requestedIds);
    }

    public PlatformUser attachRegisteredClientToPlatformUser(final UUID userId, final UUID registeredClientId) {
        Assert.notNull(registeredClientId, "RegisteredClientId cannot be null");
        final PlatformUser existingPlatformUser = loadPlatformUserById(userId);
        if (existingPlatformUser == null) {
            throw new UsernameNotFoundException("Platform user not found: " + userId);
        }
        return savePlatformUser(existingPlatformUser.attachRegisteredClientId(registeredClientId));
    }

    public int getTotalUserCount(final UUID userId) {
        return platformUserRepository.getTotalUserCount(userId);
    }

    public List<ClientUser> findClientUsersByRegisteredClientIds(final Set<UUID> registeredClientIds) {
        if (registeredClientIds == null || registeredClientIds.isEmpty()) {
            return List.of();
        }
        return userRepository.findAllByRegisteredClientIds(registeredClientIds);
    }

    public ClientUser updateClientUser(final UUID clientUserId,
                                       final Set<UUID> registeredClientIds,
                                       final ClientUserRequest request) {
        final ClientUser existingClientUser = userRepository.findByIdAndRegisteredClientIds(clientUserId, registeredClientIds)
                                                            .orElse(null);
        if (existingClientUser == null) {
            return null;
        }

        return saveUser(existingClientUser.applyRequest(request));
    }

    public void removeRemovedRegisteredClientAuthorities(final RegisteredClientModel existingRegisteredClient,
                                                         final RegisteredClientModel updatedRegisteredClient) {
        if (existingRegisteredClient == null || updatedRegisteredClient == null || existingRegisteredClient.getId() == null) {
            return;
        }

        final Set<String> removedAuthorityNames = existingRegisteredClient.removedAuthorityAndRoleNamesComparedTo(updatedRegisteredClient);
        if (removedAuthorityNames.isEmpty()) {
            return;
        }

        for (final ClientUser clientUser : findClientUsersByRegisteredClientIds(Set.of(existingRegisteredClient.getId()))) {
            final ClientUser updatedClientUser = clientUser.removeAuthoritiesNamed(removedAuthorityNames);
            if (updatedClientUser == clientUser) {
                continue;
            }

            saveUser(updatedClientUser);
        }
    }

    public Instant findSubscriptionSyncedAt(final UUID userId) {
        return platformUserRepository.findSubscriptionSyncedAt(userId);
    }

    public PlatformUser loadPlatformUserById(final UUID userId) {
        Assert.notNull(userId, "UserId cannot be null");
        return platformUserRepository.loadPlatformUserById(userId);
    }

    @Override
    public UserDetails loadUserByUsername(final String email) throws UsernameNotFoundException {
        final PlatformUser user = platformUserRepository.findByEmail(email)
                                                        .orElseThrow(() -> new UsernameNotFoundException("Platform user not found"));
        requireProvider(user, PlatformUserProvider.INTERNAL);
        return user.toSpring();
    }

}

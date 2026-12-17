package io.github.blakedunaway.authserver.integration.repository.implementation;



import io.github.blakedunaway.authserver.business.model.enums.PlatformUserProvider;
import io.github.blakedunaway.authserver.business.model.Authority;
import io.github.blakedunaway.authserver.business.model.user.ExternalPlatformUser;
import io.github.blakedunaway.authserver.business.model.user.PasswordResetAccount;
import io.github.blakedunaway.authserver.business.model.user.PlatformUserTier;
import io.github.blakedunaway.authserver.business.model.user.PlatformUser;
import io.github.blakedunaway.authserver.integration.entity.AuthorityEntity;
import io.github.blakedunaway.authserver.integration.entity.PlatformUserEntity;
import io.github.blakedunaway.authserver.integration.entity.PlatformUserTierEntity;
import io.github.blakedunaway.authserver.integration.entity.RegisteredClientEntity;
import io.github.blakedunaway.authserver.integration.repository.jpa.AuthorityJpaRepository;
import io.github.blakedunaway.authserver.integration.repository.jpa.PlatformUserJpaRepository;
import io.github.blakedunaway.authserver.integration.repository.jpa.PlatformUserTierJpaRepository;
import io.github.blakedunaway.authserver.integration.repository.jpa.RegisterClientJpaRepository;
import io.github.blakedunaway.authserver.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

import java.util.Collections;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Repository
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PlatformUserRepository {

    private final PlatformUserJpaRepository platformUserJpaRepository;

    private final UserMapper userMapper;

    private final AuthorityJpaRepository authorityJpaRepository;

    private final RegisterClientJpaRepository registerClientJpaRepository;

    private final PlatformUserTierJpaRepository platformUserTierJpaRepository;

    @Value("${auth-server.frontend.client-id}")
    private String frontEndClientId;

    public Optional<PlatformUser> findByEmail(final String email) {
        return platformUserJpaRepository.findByEmailIgnoreCase(email).map(userMapper::platformUserEntityToPlatformUser);
    }

    @Transactional
    public void updateProfile(final PlatformUser user, final String firstName, final String lastName) {
        final HashMap<String, Object> attributes = new HashMap<>(user.getUserAttributes());
        attributes.put("firstName", firstName);
        attributes.put("lastName", lastName);
        platformUserJpaRepository.updateProfile(user.getId(), attributes);
    }

    @Transactional
    public boolean changeSignIn(final PlatformUser user, final PlatformUserProvider provider, final String subject, final String passwordHash) {
        final String oldSubject = user instanceof ExternalPlatformUser external ? external.getProviderUserId() : null;
        return platformUserJpaRepository.changeSignIn(user.getId(),
                                                      user.getEmail(),
                                                      provider,
                                                      subject,
                                                      passwordHash,
                                                      user.getPasswordHash(),
                                                      oldSubject) == 1;
    }

    public PasswordResetAccount findResetAccountByEmail(final String email) {
        return platformUserJpaRepository.findResetAccountByEmailIgnoreCase(email);
    }

    public PasswordResetAccount findResetAccountById(final UUID id) {
        return platformUserJpaRepository.findResetAccountByUserId(id);
    }

    @Transactional
    public boolean resetPassword(final PasswordResetAccount user, final String newHash) {
        return platformUserJpaRepository.resetPassword(user.userId(), user.email(), user.passwordHash(), newHash) == 1;
    }

    public PlatformUserProvider findProviderByEmail(final String email) {
        return platformUserJpaRepository.findProviderByEmail(email);
    }

    public boolean existsByProviderAndProviderUserId(final PlatformUserProvider provider, final String providerUserId) {
        return platformUserJpaRepository.existsByProviderAndProviderUserId(provider, providerUserId);
    }

    @Transactional
    public PlatformUser save(final PlatformUser platformUser) {
        final PlatformUserEntity platformUserEntity = userMapper.platformUserToPlatformUserEntity(platformUser);
        final PlatformUserEntity existingPlatformUserEntity = platformUser.getId() == null
                ? null : platformUserJpaRepository.findById(platformUser.getId()).orElseThrow();
        platformUserEntity.setTier(resolveManagedTier(platformUser.getTier(), existingPlatformUserEntity));
        platformUserEntity.setAuthorities(resolveManagedAuthorities(platformUser));
        platformUserEntity.setRegisteredClients(resolveManagedRegisteredClients(platformUser));
        return userMapper.platformUserEntityToPlatformUser(platformUserJpaRepository.save(platformUserEntity));
    }

    public int getTotalUserCount(final UUID userId) {
        return platformUserJpaRepository.getTotalUserCount(userId);
    }

    public Instant findSubscriptionSyncedAt(final UUID userId) {
        return platformUserJpaRepository.findSubscriptionSyncedAt(userId);
    }

    public PlatformUser loadPlatformUserById(UUID uuid) {
        return platformUserJpaRepository.findById(uuid).map(userMapper::platformUserEntityToPlatformUser).orElse(null);
    }

    @Transactional
    public boolean updateTier(final UUID userId, final UUID tierId) {
        return platformUserJpaRepository.updateTier(userId, platformUserTierJpaRepository.getReferenceById(tierId)) == 1;
    }

    @Transactional
    public boolean markSubscriptionSynchronized(final UUID userId, final Instant syncedAt) {
        return platformUserJpaRepository.markSubscriptionSynchronized(userId, syncedAt) == 1;
    }

    private Set<AuthorityEntity> resolveManagedAuthorities(final PlatformUser platformUser) {
        final Set<String> requestedAuthorityNames = platformUser.getAuthorities() == null
                                                    ? Collections.emptySet()
                                                    : platformUser.getAuthorities()
                                                                  .stream()
                                                                  .map(Authority::getName)
                                                                  .filter(StringUtils::isNotBlank)
                                                                  .map(String::toUpperCase)
                                                                  .collect(Collectors.toSet());

        if (requestedAuthorityNames.isEmpty()) {
            return new HashSet<>();
        }

        final RegisteredClientEntity entity = registerClientJpaRepository.findByClientId(frontEndClientId).orElseThrow();

        final Set<AuthorityEntity> attachedAuthorityEntities =
                authorityJpaRepository.findAllByRegisteredClient_ClientIdAndNameIn(frontEndClientId, requestedAuthorityNames);
        final Set<String> existingAuthorityNames = attachedAuthorityEntities.stream()
                                                                            .map(AuthorityEntity::getName)
                                                                            .map(String::toUpperCase)
                                                                            .filter(requestedAuthorityNames::contains)
                                                                            .collect(Collectors.toSet());

        final Set<AuthorityEntity> createdAuthorities = requestedAuthorityNames.stream()
                                                                               .filter(name -> !existingAuthorityNames.contains(name))
                                                                               .map(name -> new AuthorityEntity(name, entity))
                                                                               .collect(Collectors.toSet());
        if (!createdAuthorities.isEmpty()) {
            attachedAuthorityEntities.addAll(authorityJpaRepository.saveAll(createdAuthorities));
        }

        return new HashSet<>(attachedAuthorityEntities);
    }

    private Set<RegisteredClientEntity> resolveManagedRegisteredClients(final PlatformUser platformUser) {
        final Set<UUID> registeredClientIds = platformUser.getRegisteredClientIds() == null
                                              ? Collections.emptySet()
                                              : platformUser.getRegisteredClientIds()
                                                            .stream()
                                                            .filter(id -> id != null)
                                                            .collect(Collectors.toCollection(HashSet::new));

        if (registeredClientIds.isEmpty()) {
            return new HashSet<>();
        }

        return registerClientJpaRepository.findAllById(registeredClientIds)
                                          .stream()
                                          .collect(Collectors.toCollection(HashSet::new));
    }

    private PlatformUserTierEntity resolveManagedTier(final PlatformUserTier requestedTier,
                                                      final PlatformUserEntity existingPlatformUserEntity) {
        if (requestedTier == null) {
            return existingPlatformUserEntity == null ? null : existingPlatformUserEntity.getTier();
        }

        if (requestedTier.getId() != null) {
            return platformUserTierJpaRepository.findById(requestedTier.getId())
                                               .orElseThrow(() -> new IllegalArgumentException("Platform user tier not found"));
        }

        if (StringUtils.isNotBlank(requestedTier.getName())) {
            return platformUserTierJpaRepository.findByTierNameIgnoreCase(requestedTier.getName())
                                               .orElseThrow(() -> new IllegalArgumentException("Platform user tier not found"));
        }

        final PlatformUserTierEntity resolvedTier = existingPlatformUserEntity == null ? null : existingPlatformUserEntity.getTier();
        Assert.notNull(resolvedTier, "Platform user tier is required");
        return resolvedTier;
    }

}

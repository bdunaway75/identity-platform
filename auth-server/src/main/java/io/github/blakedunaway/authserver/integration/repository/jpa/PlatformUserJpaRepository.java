package io.github.blakedunaway.authserver.integration.repository.jpa;


import io.github.blakedunaway.authserver.business.model.enums.PlatformUserProvider;
import io.github.blakedunaway.authserver.business.model.user.PasswordResetAccount;
import io.github.blakedunaway.authserver.integration.entity.PlatformUserEntity;
import io.github.blakedunaway.authserver.integration.entity.PlatformUserTierEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PlatformUserJpaRepository extends JpaRepository<PlatformUserEntity, UUID> {

    @Query("select user.subscriptionSyncedAt from PlatformUserEntity user where user.userId = :userId")
    Instant findSubscriptionSyncedAt(@Param("userId") UUID userId);

    Optional<PlatformUserEntity> findByEmailIgnoreCase(String email);

    PasswordResetAccount findResetAccountByEmailIgnoreCase(String email);

    PasswordResetAccount findResetAccountByUserId(UUID userId);

    @Query("select u.provider from PlatformUserEntity u where lower(u.email) = lower(:email)")
    PlatformUserProvider findProviderByEmail(@Param("email") String email);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update PlatformUserEntity u
               set u.passwordHash = :newHash, u.credentialsExpired = false, u.updatedAt = local datetime
             where u.userId = :userId and u.email = :email and u.provider = INTERNAL and u.passwordHash = :previousHash
            """)
    int resetPassword(@Param("userId") UUID userId,
                      @Param("email") String email,
                      @Param("previousHash") String previousHash,
                      @Param("newHash") String newHash);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update PlatformUserEntity u set u.userAttributes = :attributes, u.updatedAt = local datetime where u.userId = :id")
    int updateProfile(@Param("id") UUID id, @Param("attributes") Map<String, Object> attributes);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update PlatformUserEntity u set u.provider = :provider, u.providerUserId = :subject,
                u.passwordHash = :password, u.credentialsExpired = false, u.updatedAt = local datetime
            where u.userId = :id and u.email = :email and u.provider <> :provider
              and (u.passwordHash = :oldPassword or u.providerUserId = :oldSubject)
            """)
    int changeSignIn(@Param("id") UUID id,
                     @Param("email") String email,
                     @Param("provider") PlatformUserProvider provider,
                     @Param("subject") String subject,
                     @Param("password") String password,
                     @Param("oldPassword") String oldPassword,
                     @Param("oldSubject") String oldSubject);

    boolean existsByProviderAndProviderUserId(PlatformUserProvider provider, String providerUserId);


    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update PlatformUserEntity platformUser set platformUser.tier = :tier where platformUser.userId = :userId")
    int updateTier(@Param("userId") UUID userId, @Param("tier") PlatformUserTierEntity tier);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update PlatformUserEntity user set user.subscriptionSyncedAt = :syncedAt where user.userId = :userId")
    int markSubscriptionSynchronized(@Param("userId") UUID userId, @Param("syncedAt") Instant syncedAt);

    @Query(value = """
            select count(*)
            from auth.platform_user platform_user
            join auth.user_clients platform_user_client on platform_user_client.user_id = platform_user.id
            join auth.registered_client registered_client on registered_client.registered_client_id = platform_user_client.registered_client_id
            join auth.client_user client_user on client_user.client_id = registered_client.client_id
            where platform_user.id = :userId
            """, nativeQuery = true)
    int getTotalUserCount(@Param("userId") UUID userId);

}

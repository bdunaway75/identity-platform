package io.github.blakedunaway.authserver.integration.entity;

import io.github.blakedunaway.authserver.business.model.enums.PlatformUserProvider;
import jakarta.persistence.AssociationOverride;
import jakarta.persistence.AssociationOverrides;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "platform_user", uniqueConstraints = @UniqueConstraint(columnNames = {"provider", "provider_user_id"}))
@AttributeOverrides({
        @AttributeOverride(name = "email", column = @Column(name = "email")),
        @AttributeOverride(name = "passwordHash", column = @Column(name = "password_hash"))
})
@AssociationOverrides({
        @AssociationOverride(
                name = "authorities",
                joinTable = @JoinTable(
                        name = "platform_user_authorities",
                        joinColumns = @JoinColumn(name = "user_id"),
                        inverseJoinColumns = @JoinColumn(name = "authority_id")
                )
        )
})
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class PlatformUserEntity extends AbstractUserEntity {

    public PlatformUserEntity(
            final UUID userId,
            final Set<RegisteredClientEntity> registeredClients,
            final String email,
            final String passwordHash,
            final boolean isVerified,
            final LocalDateTime createdAt,
            final LocalDateTime updatedAt,
            final Map<String, Object> userAttributes,
            final Set<AuthorityEntity> authorities,
            final boolean locked,
            final boolean expired,
            final boolean credentialsExpired
    ) {
        super(
                userId,
                email,
                passwordHash,
                isVerified,
                createdAt,
                updatedAt,
                userAttributes,
                authorities,
                locked,
                expired,
                credentialsExpired
        );
        this.registeredClients = registeredClients;
    }

    @Enumerated(EnumType.STRING)
    @Column(name = "provider", nullable = false)
    private PlatformUserProvider provider;

    @Column(name = "provider_user_id")
    private String providerUserId;

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
            name = "user_clients",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "registered_client_id")
    )
    private Set<RegisteredClientEntity> registeredClients;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "tier_id")
    private PlatformUserTierEntity tier;

    @Column(name = "subscription_synced_at")
    private Instant subscriptionSyncedAt;


}

package io.github.blakedunaway.authserver.business.service;

import io.github.blakedunaway.authserver.business.model.enums.PlatformUserProvider;
import io.github.blakedunaway.authserver.business.model.user.PasswordResetAccount;
import io.github.blakedunaway.authserver.config.redis.RedisStore;
import io.github.blakedunaway.authserver.integration.repository.implementation.PlatformUserRepository;
import io.github.blakedunaway.authserver.security.token.TokenHasher;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PasswordResetService {

    private final PlatformUserRepository users;

    private final RedisStore redis;

    private final EmailService emailService;

    private final PasswordEncoder passwordEncoder;

    @Value("${auth-server.issuer}")
    private String issuer;

    @Getter
    @Value("${auth-server.password-reset.ttl-minutes:5}")
    private long ttlMinutes;

    private static String resetKey(final PasswordResetAccount user) {
        return "password-reset:" + user.userId();
    }

    private static String digest(final PasswordResetAccount user, final String code) {
        return TokenHasher.hmacRaw(code + ":" + user.email() + ":" + user.passwordHash());
    }

    @Async
    public void requestReset(final String email) {
        final PasswordResetAccount user = users.findResetAccountByEmail(email.trim());
        if (user == null || user.provider() != PlatformUserProvider.INTERNAL) {
            return;
        }

        final String code = user.userId() + "." + UUID.randomUUID();
        final String key = resetKey(user);
        final String digest = digest(user, code);
        if (!redis.putIfAbsent(key, digest, Duration.ofMinutes(ttlMinutes))) {
            return;
        }
        try {
            emailService.sendTemplateEmail(user.email(),
                                           "Reset your Identity Platform password", "password-reset-email.ftlh",
                                           Map.of("resetUrl", issuer + "/platform/reset-password?code=" + code, "ttlMinutes", ttlMinutes));
        } catch (final RuntimeException failure) {
            redis.removeIfEqual(key, digest);
            throw failure;
        }
    }

    public boolean isValid(final String code) {
        final PasswordResetAccount user = resolveUser(code);
        return user != null && digest(user, code).equals(redis.get(resetKey(user)));
    }

    public boolean resetPassword(final String code, final String password) {
        final PasswordResetAccount user = resolveUser(code);
        if (user == null || !redis.removeIfEqual(resetKey(user), digest(user, code))) {
            return false;
        }
        return users.resetPassword(user, passwordEncoder.encode(password));
    }

    private PasswordResetAccount resolveUser(final String code) {
        final String[] parts = code.split("\\.", 2);
        if (parts.length != 2) {
            return null;
        }
        final UUID id;
        try {
            id = UUID.fromString(parts[0]);
        } catch (final IllegalArgumentException invalidCode) {
            return null;
        }
        final PasswordResetAccount user = users.findResetAccountById(id);
        return user != null && user.provider() == PlatformUserProvider.INTERNAL ? user : null;
    }

}

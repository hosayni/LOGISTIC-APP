package com.smartlogistics.gateway.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
public class TokenSessionService {

    public static final String BLACKLIST_PREFIX = "jwt:blacklist:";
    public static final String REFRESH_ACTIVE_PREFIX = "jwt:refresh:active:";
    public static final String REFRESH_USED_PREFIX = "jwt:refresh:used:";
    public static final String REFRESH_FAMILY_PREFIX = "jwt:refresh:family:";

    private final ReactiveStringRedisTemplate redisTemplate;
    private final boolean redisEnabled;

    // Thread-safe in-memory fallback for unit tests / offline mode when Redis is disabled.
    private final Map<String, ExpiringEntry> localStore = new ConcurrentHashMap<>();

    public TokenSessionService() {
        this(null, false);
    }

    @Autowired
    public TokenSessionService(
            @Autowired(required = false) ReactiveStringRedisTemplate redisTemplate,
            @Value("${app.jwt.redis-enabled:true}") boolean redisEnabled
    ) {
        this.redisTemplate = redisTemplate;
        this.redisEnabled = redisEnabled;
    }

    private boolean useRedis() {
        return redisEnabled && redisTemplate != null;
    }

    public Mono<Void> blacklistAccessToken(String jti, Duration ttl) {
        if (jti == null || jti.isBlank() || ttl == null || ttl.isZero() || ttl.isNegative()) {
            return Mono.empty();
        }
        return setKey(BLACKLIST_PREFIX + jti, "revoked", ttl);
    }

    public Mono<Boolean> isAccessTokenBlacklisted(String jti) {
        if (jti == null || jti.isBlank()) {
            return Mono.just(false);
        }
        if (useRedis()) {
            return redisTemplate.hasKey(BLACKLIST_PREFIX + jti)
                    .defaultIfEmpty(false)
                    .onErrorResume(ex -> {
                        log.warn("Erreur Redis lors de la vérification blacklist JWT jti={}: {}", jti, ex.getMessage());
                        return Mono.just(false);
                    });
        }
        return Mono.just(getLocal(BLACKLIST_PREFIX + jti) != null);
    }

    public Mono<Void> storeRefreshToken(String jti, String familyId, String email, Duration ttl) {
        if (jti == null || jti.isBlank() || familyId == null || familyId.isBlank()) {
            return Mono.empty();
        }
        Duration effectiveTtl = (ttl == null || ttl.isZero() || ttl.isNegative()) ? Duration.ofDays(7) : ttl;
        String value = familyId + "|" + (email == null ? "" : email);
        return setKey(REFRESH_ACTIVE_PREFIX + jti, value, effectiveTtl)
                .then(setKey(REFRESH_FAMILY_PREFIX + familyId, jti, effectiveTtl));
    }

    public Mono<RotationResult> rotateRefreshToken(
            String oldJti,
            String familyId,
            String newJti,
            String email,
            Duration ttl
    ) {
        if (oldJti == null || oldJti.isBlank() || familyId == null || familyId.isBlank()) {
            return Mono.just(RotationResult.INVALID_OR_REVOKED);
        }
        Duration effectiveTtl = (ttl == null || ttl.isZero() || ttl.isNegative()) ? Duration.ofDays(7) : ttl;

        return getKey(REFRESH_USED_PREFIX + oldJti)
                .flatMap(usedFamily -> revokeFamily(familyId)
                        .thenReturn(RotationResult.REUSE_DETECTED))
                .switchIfEmpty(Mono.defer(() ->
                        getKey(REFRESH_ACTIVE_PREFIX + oldJti)
                                .flatMap(activeVal -> getKey(REFRESH_FAMILY_PREFIX + familyId)
                                        .flatMap(currentActiveJti -> {
                                            if (!oldJti.equals(currentActiveJti)) {
                                                return revokeFamily(familyId)
                                                        .thenReturn(RotationResult.REUSE_DETECTED);
                                            }
                                            return deleteKey(REFRESH_ACTIVE_PREFIX + oldJti)
                                                    .then(setKey(REFRESH_USED_PREFIX + oldJti, familyId, effectiveTtl))
                                                    .then(storeRefreshToken(newJti, familyId, email, effectiveTtl))
                                                    .thenReturn(RotationResult.ROTATED);
                                        })
                                        .defaultIfEmpty(RotationResult.INVALID_OR_REVOKED))
                                .defaultIfEmpty(RotationResult.INVALID_OR_REVOKED)
                ));
    }

    public Mono<Void> revokeRefreshSession(String jti, String familyId, Duration ttl) {
        Duration effectiveTtl = (ttl == null || ttl.isZero() || ttl.isNegative()) ? Duration.ofDays(7) : ttl;
        Mono<Void> markUsed = (jti == null || jti.isBlank())
                ? Mono.empty()
                : deleteKey(REFRESH_ACTIVE_PREFIX + jti)
                        .then(setKey(REFRESH_USED_PREFIX + jti, familyId == null ? "" : familyId, effectiveTtl));
        Mono<Void> clearFamily = (familyId == null || familyId.isBlank())
                ? Mono.empty()
                : revokeFamily(familyId);
        return markUsed.then(clearFamily);
    }

    private Mono<Void> revokeFamily(String familyId) {
        return getKey(REFRESH_FAMILY_PREFIX + familyId)
                .flatMap(activeJti -> deleteKey(REFRESH_ACTIVE_PREFIX + activeJti))
                .then(deleteKey(REFRESH_FAMILY_PREFIX + familyId));
    }

    private Mono<Void> setKey(String key, String value, Duration ttl) {
        if (useRedis()) {
            return redisTemplate.opsForValue().set(key, value, ttl).then();
        }
        localStore.put(key, new ExpiringEntry(value, Instant.now().plus(ttl)));
        return Mono.empty();
    }

    private Mono<String> getKey(String key) {
        if (useRedis()) {
            return redisTemplate.opsForValue().get(key);
        }
        return Mono.justOrEmpty(getLocal(key));
    }

    private Mono<Void> deleteKey(String key) {
        if (useRedis()) {
            return redisTemplate.delete(key).then();
        }
        localStore.remove(key);
        return Mono.empty();
    }

    private String getLocal(String key) {
        ExpiringEntry entry = localStore.get(key);
        if (entry == null) {
            return null;
        }
        if (Instant.now().isAfter(entry.expiresAt())) {
            localStore.remove(key);
            return null;
        }
        return entry.value();
    }

    public enum RotationResult {
        ROTATED,
        REUSE_DETECTED,
        INVALID_OR_REVOKED
    }

    private record ExpiringEntry(String value, Instant expiresAt) {
    }
}

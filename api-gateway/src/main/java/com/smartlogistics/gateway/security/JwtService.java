package com.smartlogistics.gateway.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {

    public static final String TOKEN_TYPE_ACCESS = "access";
    public static final String TOKEN_TYPE_REFRESH = "refresh";
    public static final String CLAIM_TYPE = "type";
    public static final String CLAIM_FAMILY_ID = "fid";
    public static final String CLAIM_USER_ID = "userId";
    public static final long DEFAULT_ACCESS_EXPIRATION_MS = 900_000L; // 15 min
    public static final long DEFAULT_REFRESH_EXPIRATION_MS = 604_800_000L; // 7 days

    private final SecretKey signingKey;
    private final long expirationMs;
    private final long refreshExpirationMs;

    public JwtService(String secret, long expirationMs) {
        this(secret, expirationMs, DEFAULT_REFRESH_EXPIRATION_MS);
    }

    @Autowired
    public JwtService(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.expiration-ms:900000}") long expirationMs,
            @Value("${app.jwt.refresh-expiration-ms:604800000}") long refreshExpirationMs
    ) {
        this.signingKey = buildSigningKey(secret);
        this.expirationMs = expirationMs;
        this.refreshExpirationMs = refreshExpirationMs;
    }

    private SecretKey buildSigningKey(String secret) {
        byte[] keyBytes;
        try {
            byte[] decoded = Decoders.BASE64.decode(secret);
            keyBytes = decoded.length >= 32 ? decoded : secret.getBytes(StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        }
        return Keys.hmacShaKeyFor(keyBytes);
    }

    public String generateToken(UserAccount user) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + expirationMs);
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(user.email())
                .claim(CLAIM_USER_ID, user.id())
                .claim("role", user.role().name())
                .claim("fullName", user.fullName())
                .claim(CLAIM_TYPE, TOKEN_TYPE_ACCESS)
                .issuedAt(now)
                .expiration(expiry)
                .signWith(signingKey)
                .compact();
    }

    public String generateRefreshToken(UserAccount user) {
        return generateRefreshToken(user, UUID.randomUUID().toString());
    }

    public String generateRefreshToken(UserAccount user, String familyId) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + refreshExpirationMs);
        String resolvedFamilyId = (familyId == null || familyId.isBlank())
                ? UUID.randomUUID().toString()
                : familyId;
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(user.email())
                .claim(CLAIM_USER_ID, user.id())
                .claim("role", user.role().name())
                .claim("fullName", user.fullName())
                .claim(CLAIM_TYPE, TOKEN_TYPE_REFRESH)
                .claim(CLAIM_FAMILY_ID, resolvedFamilyId)
                .issuedAt(now)
                .expiration(expiry)
                .signWith(signingKey)
                .compact();
    }

    public Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public boolean isTokenValid(String token) {
        try {
            Claims claims = extractAllClaims(token);
            return claims.getExpiration() != null && claims.getExpiration().after(new Date());
        } catch (JwtException | IllegalArgumentException ex) {
            return false;
        }
    }

    public boolean isAccessTokenValid(String token) {
        try {
            Claims claims = extractAllClaims(token);
            if (claims.getExpiration() == null || !claims.getExpiration().after(new Date())) {
                return false;
            }
            String type = claims.get(CLAIM_TYPE, String.class);
            return type == null || TOKEN_TYPE_ACCESS.equals(type);
        } catch (JwtException | IllegalArgumentException ex) {
            return false;
        }
    }

    public boolean isRefreshTokenValid(String token) {
        try {
            Claims claims = extractAllClaims(token);
            if (claims.getExpiration() == null || !claims.getExpiration().after(new Date())) {
                return false;
            }
            return TOKEN_TYPE_REFRESH.equals(claims.get(CLAIM_TYPE, String.class))
                    && claims.getId() != null
                    && !claims.getId().isBlank();
        } catch (JwtException | IllegalArgumentException ex) {
            return false;
        }
    }

    public Long extractUserId(String token) {
        Object userIdClaim = extractAllClaims(token).get(CLAIM_USER_ID);
        if (userIdClaim instanceof Number number) {
            return number.longValue();
        }
        return null;
    }

    public String extractEmail(String token) {
        return extractAllClaims(token).getSubject();
    }

    public String extractRole(String token) {
        return extractAllClaims(token).get("role", String.class);
    }

    public String extractFullName(String token) {
        return extractAllClaims(token).get("fullName", String.class);
    }

    public String extractJti(String token) {
        return extractAllClaims(token).getId();
    }

    public String extractTokenType(String token) {
        return extractAllClaims(token).get(CLAIM_TYPE, String.class);
    }

    public String extractFamilyId(String token) {
        return extractAllClaims(token).get(CLAIM_FAMILY_ID, String.class);
    }

    public Duration extractRemainingTtl(String token) {
        Date expiration = extractAllClaims(token).getExpiration();
        if (expiration == null) {
            return Duration.ZERO;
        }
        long remainingMs = expiration.getTime() - System.currentTimeMillis();
        return remainingMs > 0 ? Duration.ofMillis(remainingMs) : Duration.ZERO;
    }

    public long getExpirationMs() {
        return expirationMs;
    }

    public long getRefreshExpirationMs() {
        return refreshExpirationMs;
    }
}

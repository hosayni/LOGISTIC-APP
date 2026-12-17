package com.smartlogistics.tracking.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.io.Encoders;
import io.jsonwebtoken.security.Keys;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {

    private SecretKey key;
    private JwtService jwtService;

    @BeforeEach
    void setUp() {

        key = Jwts.SIG.HS256.key().build();

        String secret = Encoders.BASE64.encode(
                key.getEncoded());

        jwtService = new JwtService(secret);
    }

    private String createToken(
            SecretKey signingKey,
            String role,
            long expirationOffset) {

        return Jwts.builder()
                .subject("test@smartlogistics.com")
                .claim("role", role)
                .issuedAt(new Date())
                .expiration(new Date(
                        System.currentTimeMillis()
                        + expirationOffset))
                .signWith(signingKey)
                .compact();
    }

    @Test
    void shouldAcceptValidAdminToken() {

        String token = createToken(
                key, "ADMIN", 3600000);

        Claims claims = jwtService.validateToken(token);

        assertEquals("ADMIN",
                claims.get("role", String.class));

        assertEquals("test@smartlogistics.com",
                claims.getSubject());
    }

    @Test
    void shouldRejectExpiredToken() {

        String token = createToken(
                key, "CLIENT", -60000);

        assertThrows(JwtException.class,
                () -> jwtService.validateToken(token));
    }

    @Test
    void shouldRejectInvalidToken() {

        assertThrows(JwtException.class,
                () -> jwtService.validateToken("invalid-token"));
    }

    @Test
    void shouldRejectWrongSignature() {

        SecretKey wrongKey =
                Jwts.SIG.HS256.key().build();

        String token = createToken(
                wrongKey, "ADMIN", 3600000);

        assertThrows(JwtException.class,
                () -> jwtService.validateToken(token));
    }

    @Test
    void shouldRejectTokenWithoutExpiration() {

        String token = Jwts.builder()
                .subject("test@smartlogistics.com")
                .claim("role", "ADMIN")
                .signWith(key)
                .compact();

        assertThrows(JwtException.class,
                () -> jwtService.validateToken(token));
    }
}

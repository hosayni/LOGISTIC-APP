package com.smartlogistics.tracking.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

@Service
public class JwtService {

    private final SecretKey signingKey;

    public JwtService(@Value("${app.jwt.secret}") String secret) {

        byte[] keyBytes;

        try {
            byte[] decoded = Decoders.BASE64.decode(secret);

            keyBytes = decoded.length >= 32
                    ? decoded
                    : secret.getBytes(StandardCharsets.UTF_8);

        } catch (IllegalArgumentException ex) {
            keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        }

        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
    }

    public Claims validateToken(String token) {

        Claims claims = Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        if (claims.getExpiration() == null
                || !claims.getExpiration().after(new Date())
                || claims.getSubject() == null) {

            throw new JwtException("Invalid token");
        }

        return claims;
    }
}

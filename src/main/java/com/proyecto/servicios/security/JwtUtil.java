package com.proyecto.servicios.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

/**
 * Componente de utilerías JWT para la generación, extracción y validación de tokens.
 */
@Component
@Slf4j
public class JwtUtil {

    @Value("${jwt.secret:9a2f8c7b6e5d4c3b2a109876543210fedcba9876543210123456789abcdef0123}")
    private String secret;

    @Value("${jwt.expiration-ms:86400000}")
    private long expirationMs;

    private SecretKey getSigningKey() {
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        return Keys.hmacShaKeyFor(keyBytes);
    }

    public String generateToken(String username, Long clienteId) {
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + expirationMs);

        // jti aleatorio: evita tokens idénticos cuando dos inicios de sesión ocurren en el mismo segundo,
        // lo que violaba la restricción UNIQUE de sesiones.token_sesion.
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(username)
                .claim("clienteId", clienteId)
                .issuedAt(now)
                .expiration(expiryDate)
                .signWith(getSigningKey())
                .compact();
    }

    public String getUsernameFromToken(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();

        return claims.getSubject();
    }

    public boolean validateToken(String token) {
        try {
            Jwts.parser()
                    .verifyWith(getSigningKey())
                    .build()
                    .parseSignedClaims(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            log.warn("Token JWT inválido o malformado: {}", e.getMessage());
            return false;
        }
    }
}

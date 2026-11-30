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

    /** Claim que distingue el JWT de acceso del token temporal del segundo factor. */
    public static final String CLAIM_TIPO = "tipo";
    public static final String TIPO_ACCESO = "ACCESO";
    public static final String TIPO_PRE_2FA = "PRE_2FA";
    public static final String CLAIM_ETAPA = "etapa";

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
                .claim(CLAIM_TIPO, TIPO_ACCESO)
                .issuedAt(now)
                .expiration(expiryDate)
                .signWith(getSigningKey())
                .compact();
    }

    /**
     * Token temporal emitido tras validar la contraseña, mientras falta el segundo factor.
     * No crea sesión y el filtro JWT lo rechaza en cualquier endpoint protegido.
     *
     * @param etapa VERIFICACION (el usuario ya tiene 2FA) o CONFIGURACION (debe configurarlo).
     */
    public String generarTokenPendiente(String username, String etapa, long vigenciaSegundos) {
        Date now = new Date();
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(username)
                .claim(CLAIM_TIPO, TIPO_PRE_2FA)
                .claim(CLAIM_ETAPA, etapa)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + vigenciaSegundos * 1000))
                .signWith(getSigningKey())
                .compact();
    }

    /**
     * Valida un token temporal del segundo factor y devuelve sus claims.
     *
     * @throws JwtException si la firma es inválida, expiró o no es un token PRE_2FA.
     */
    public Claims validarTokenPendiente(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
        if (!TIPO_PRE_2FA.equals(claims.get(CLAIM_TIPO, String.class))) {
            throw new JwtException("El token no corresponde a una verificación en dos pasos pendiente.");
        }
        return claims;
    }

    /** True solo para el JWT de acceso emitido después de validar ambos factores. */
    public boolean esTokenDeAcceso(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(getSigningKey())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            return TIPO_ACCESO.equals(claims.get(CLAIM_TIPO, String.class));
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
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

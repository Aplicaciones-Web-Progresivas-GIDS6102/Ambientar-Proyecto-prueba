package com.proyecto.servicios.security;

import com.proyecto.servicios.entity.Sesion;
import com.proyecto.servicios.repositorys.SesionRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Optional;

/**
 * Filtro de Seguridad JWT con control estricto de inactividad de 5 minutos.
 * Protege todas las rutas de negocio y pagos, exceptuando endpoints públicos de autenticación,
 * onboarding y consulta de catálogo de productos.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    private final SesionRepository sesionRepository;

    @Value("${jwt.session-inactivity-minutes:5}")
    private long inactivityTimeoutMinutes;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) throws ServletException {
        String path = request.getRequestURI();
        String method = request.getMethod();

        // Rutas públicas de Autenticación, Swagger y catálogo de productos GestoPago
        if (path.startsWith("/auth/") ||
            path.startsWith("/v3/api-docs") ||
            path.startsWith("/swagger-ui") ||
            path.startsWith("/swagger-resources") ||
            path.startsWith("/webjars") ||
            path.startsWith("/api/v1/gestopago/productos") ||
            path.startsWith("/gestopago/productos") ||
            path.startsWith("/api/v1/gestopago/sincronizar") ||
            path.startsWith("/api/v1/productos") ||
            path.startsWith("/api/v1/catalogos/") ||
            ("POST".equalsIgnoreCase(method)
                    && ("/api/v1/registro".equals(path) || "/api/v1/registro/correo/disponibilidad".equals(path)))) {
            return true;
        }

        // Onboarding público de creación de cliente (POST /clientes y POST /api/v1/clientes)
        if ("POST".equalsIgnoreCase(method) &&
            ("/clientes".equals(path) || "/clientes/".equals(path) ||
             "/api/v1/clientes".equals(path) || "/api/v1/clientes/".equals(path))) {
            return true;
        }

        return false;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        String token = parseBearerToken(request);

        if (StringUtils.hasText(token) && jwtUtil.validateToken(token)) {
            // Solo el JWT de acceso (emitido tras validar contraseña Y segundo factor) autentica.
            // El token temporal del segundo factor (PRE_2FA) y los tokens antiguos sin tipo se rechazan.
            if (!jwtUtil.esTokenDeAcceso(token)) {
                log.warn("Intento de acceso con un token que no completó la verificación en dos pasos.");
                ErrorResponseWriter.escribir(response, HttpStatus.UNAUTHORIZED,
                        "Debe completar la verificación en dos pasos para acceder.");
                return;
            }
            String username = jwtUtil.getUsernameFromToken(token);

            // Verificar sesión activa e inactividad en la base de datos
            Optional<Sesion> sesionOpt = sesionRepository.findByTokenSesion(token);

            if (sesionOpt.isPresent()) {
                Sesion sesion = sesionOpt.get();

                if (!Boolean.TRUE.equals(sesion.getActiva())) {
                    log.warn("Intento de acceso con sesión inactiva/cerrada para usuario: {}", username);
                    ErrorResponseWriter.escribir(response, HttpStatus.UNAUTHORIZED, "La sesión del usuario ha sido inhabilitada.");
                    return;
                }

                // Control de inactividad de 5 minutos (o configurado)
                LocalDateTime ahora = LocalDateTime.now();
                LocalDateTime limiteInactividad = sesion.getFechaUltimaActividad().plusMinutes(inactivityTimeoutMinutes);

                if (ahora.isAfter(limiteInactividad)) {
                    log.warn("Sesión expirada por inactividad (>{} min) para usuario: {}", inactivityTimeoutMinutes, username);
                    sesion.setActiva(false);
                    sesionRepository.save(sesion);
                    ErrorResponseWriter.escribir(response, HttpStatus.UNAUTHORIZED, "Sesión expirada por inactividad de " + inactivityTimeoutMinutes + " minutos.");
                    return;
                }

                // Actualizar fecha de última actividad (heartbeat de sesión activa)
                sesion.setFechaUltimaActividad(ahora);
                sesionRepository.save(sesion);

                // Autenticar en el SecurityContext de Spring Security
                UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                        username, null, Collections.emptyList());
                SecurityContextHolder.getContext().setAuthentication(authentication);
            }
        }

        filterChain.doFilter(request, response);
    }

    private String parseBearerToken(HttpServletRequest request) {
        String headerAuth = request.getHeader("Authorization");
        if (StringUtils.hasText(headerAuth) && headerAuth.startsWith("Bearer ")) {
            return headerAuth.substring(7);
        }
        return null;
    }

}

package com.proyecto.servicios.security;

import com.proyecto.servicios.entity.Sesion;
import com.proyecto.servicios.repositorys.SesionRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Escenarios 6 y 7: rutas/endpoints protegidos con un token que no completó el segundo factor.
 */
class JwtAuthenticationFilterTest {

    private static final String SECRETO = "clave-de-pruebas-para-firmar-tokens-jwt-hmac-sha256!!";

    private JwtUtil jwtUtil;
    private SesionRepository sesionRepository;
    private JwtAuthenticationFilter filtro;
    private FilterChain cadena;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret", SECRETO);
        ReflectionTestUtils.setField(jwtUtil, "expirationMs", 86400000L);
        sesionRepository = mock(SesionRepository.class);
        filtro = new JwtAuthenticationFilter(jwtUtil, sesionRepository);
        ReflectionTestUtils.setField(filtro, "inactivityTimeoutMinutes", 5L);
        cadena = mock(FilterChain.class);
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    private MockHttpServletResponse llamar(String token) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/cuentas/cliente");
        if (token != null) {
            request.addHeader("Authorization", "Bearer " + token);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        filtro.doFilter(request, response, cadena);
        return response;
    }

    @Test
    @DisplayName("7) El token pendiente del segundo factor (solo contraseña) es rechazado con 401")
    void tokenPendienteRechazado() throws Exception {
        String pendiente = jwtUtil.generarTokenPendiente("lizeth", "VERIFICACION", 600);

        MockHttpServletResponse response = llamar(pendiente);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString(StandardCharsets.UTF_8)).contains("verificación en dos pasos");
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(cadena, never()).doFilter(any(), any());
        verifyNoInteractions(sesionRepository);
    }

    @Test
    @DisplayName("7) Un token antiguo (emitido antes del 2FA obligatorio, sin tipo) ya no da acceso")
    void tokenAntiguoSinTipoRechazado() throws Exception {
        String antiguo = Jwts.builder()
                .subject("lizeth").claim("clienteId", 1L)
                .issuedAt(new Date()).expiration(new Date(System.currentTimeMillis() + 60000))
                .signWith(Keys.hmacShaKeyFor(SECRETO.getBytes(StandardCharsets.UTF_8)))
                .compact();

        assertThat(llamar(antiguo).getStatus()).isEqualTo(401);
        verify(cadena, never()).doFilter(any(), any());
    }

    @Test
    @DisplayName("6) Sin token no se autentica: la ruta privada queda bloqueada por Spring Security")
    void sinToken() throws Exception {
        llamar(null);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    @DisplayName("Un token de acceso sin sesión registrada no autentica")
    void tokenDeAccesoSinSesion() throws Exception {
        String acceso = jwtUtil.generateToken("lizeth", 1L);
        when(sesionRepository.findByTokenSesion(acceso)).thenReturn(Optional.empty());

        llamar(acceso);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    @DisplayName("8) Token de acceso (ambos factores) con sesión activa: acceso normal")
    void tokenDeAccesoConSesion() throws Exception {
        String acceso = jwtUtil.generateToken("lizeth", 1L);
        Sesion sesion = Sesion.builder().activa(true).fechaUltimaActividad(LocalDateTime.now()).build();
        when(sesionRepository.findByTokenSesion(acceso)).thenReturn(Optional.of(sesion));

        MockHttpServletResponse response = llamar(acceso);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(SecurityContextHolder.getContext().getAuthentication().getName()).isEqualTo("lizeth");
        verify(cadena).doFilter(any(), any());
    }

    @Test
    @DisplayName("JwtUtil distingue token de acceso, token pendiente y tokens inválidos")
    void distincionDeTokens() {
        assertThat(jwtUtil.esTokenDeAcceso(jwtUtil.generateToken("a", 1L))).isTrue();
        assertThat(jwtUtil.esTokenDeAcceso(jwtUtil.generarTokenPendiente("a", "VERIFICACION", 60))).isFalse();
        assertThat(jwtUtil.esTokenDeAcceso("basura")).isFalse();
        assertThat(jwtUtil.validarTokenPendiente(jwtUtil.generarTokenPendiente("a", "CONFIGURACION", 60))
                .get(JwtUtil.CLAIM_ETAPA, String.class)).isEqualTo("CONFIGURACION");
    }

    @Test
    @DisplayName("La consulta de disponibilidad del correo del registro es pública (no exige token)")
    void disponibilidadCorreoPublica() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/registro/correo/disponibilidad");
        request.addHeader("Authorization", "Bearer token-invalido");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filtro.doFilter(request, response, cadena);

        assertThat(response.getStatus()).isEqualTo(200);
        verify(cadena).doFilter(request, response);
        verifyNoInteractions(sesionRepository);
    }
}

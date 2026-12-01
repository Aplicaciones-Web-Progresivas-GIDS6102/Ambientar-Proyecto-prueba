package com.proyecto.servicios.config;

import com.proyecto.servicios.security.ErrorResponseWriter;
import com.proyecto.servicios.security.JwtAuthenticationFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * Configuración central de Spring Security con arquitectura de filtros JWT y contraseñas BCrypt.
 */
@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authConfig) throws Exception {
        return authConfig.getAuthenticationManager();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOriginPatterns(List.of("*"));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setExposedHeaders(List.of("Authorization"));
        // La autenticación viaja en el encabezado Authorization (Bearer), no en cookies: no se permiten credenciales.
        configuration.setAllowCredentials(false);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    @SuppressWarnings("java:S4502") // API REST sin estado (Stateless) con JWT Bearer en encabezado Authorization, no utiliza cookies vulnerables a CSRF
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Sin token válido (ausente, mal formado o expirado) responder 401 con formato GenericResponse, no 403
                .exceptionHandling(ex -> ex.authenticationEntryPoint((request, response, authException) ->
                        ErrorResponseWriter.escribir(response, HttpStatus.UNAUTHORIZED,
                                "Autenticación requerida: envíe un token JWT válido en el encabezado Authorization.")))
                .authorizeHttpRequests(auth -> auth
                        // Rutas públicas de Swagger / OpenAPI
                        .requestMatchers(
                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/swagger-resources/**",
                                "/webjars/**"
                        ).permitAll()
                        // Rutas públicas de Autenticación y Registro Onboarding
                        .requestMatchers("/auth/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/clientes", "/api/v1/clientes").permitAll()
                        // Registro integral y catalogos publicos del formulario de registro
                        .requestMatchers(HttpMethod.POST, "/api/v1/registro", "/api/v1/registro/correo/disponibilidad").permitAll()
                        .requestMatchers("/api/v1/catalogos/**").permitAll()
                        // Catálogo público de productos GestoPago
                        .requestMatchers(
                                "/gestopago/productos",
                                "/api/v1/gestopago/productos",
                                "/api/v1/gestopago/sincronizar",
                                "/api/v1/productos/**"
                        ).permitAll()
                        // Endpoints de Pagos de GestoPago (requieren autenticación JWT)
                        .requestMatchers("/api/v1/gestopago/pagos/**").authenticated()
                        // Endpoints bancarios protegidos
                        .anyRequest().authenticated()
                )
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}

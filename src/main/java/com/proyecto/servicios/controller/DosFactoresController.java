package com.proyecto.servicios.controller;

import com.proyecto.servicios.dto.TotpCodigoRequestDTO;
import com.proyecto.servicios.model.GenericResponse;
import com.proyecto.servicios.service.DosFactoresService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Gestión de la verificación en dos pasos con la sesión iniciada (requiere el JWT de acceso).
 * Google Authenticator se gestiona en /api/v1/usuarios/totp; aquí se consulta el estado de ambos métodos
 * y se activa o desactiva la verificación por correo. Siempre debe quedar al menos un método activo.
 */
@RestController
@RequestMapping("/api/v1/usuarios/2fa")
@RequiredArgsConstructor
@Tag(name = "Verificación en dos pasos", description = "Estado de los métodos 2FA y verificación por correo")
public class DosFactoresController {

    private final DosFactoresService dosFactoresService;

    @Operation(summary = "Estado de la verificación en dos pasos", description = "Indica si TOTP y/o correo están activos.")
    @GetMapping(value = "/estado", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<GenericResponse> estado(Authentication authentication) {
        return ok("Estado de la verificación en dos pasos.", dosFactoresService.estado(usuario(authentication)));
    }

    @Operation(summary = "Enviar código para gestionar la verificación por correo")
    @PostMapping(value = "/correo/enviar", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<GenericResponse> enviar(Authentication authentication) {
        String correo = dosFactoresService.enviarCodigoGestion(usuario(authentication));
        return ok("Te enviamos un código a " + correo + ".", Map.of("correoEnmascarado", correo));
    }

    @Operation(summary = "Activar la verificación por correo")
    @PostMapping(value = "/correo/activar", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<GenericResponse> activar(@Valid @RequestBody TotpCodigoRequestDTO request,
                                                   Authentication authentication) {
        dosFactoresService.activarCorreo(usuario(authentication), request.getCodigo());
        return ok("Verificación por correo activada.", Map.of("correo", true));
    }

    @Operation(summary = "Desactivar la verificación por correo", description = "Solo si Google Authenticator está activo.")
    @PostMapping(value = "/correo/desactivar", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<GenericResponse> desactivar(@Valid @RequestBody TotpCodigoRequestDTO request,
                                                      Authentication authentication) {
        dosFactoresService.desactivarCorreo(usuario(authentication), request.getCodigo());
        return ok("Verificación por correo desactivada.", Map.of("correo", false));
    }

    private static ResponseEntity<GenericResponse> ok(String mensaje, Object data) {
        return ResponseEntity.ok(GenericResponse.builder().codigo(0).mensaje(mensaje).data(data).build());
    }

    private static String usuario(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()
                || "anonymousUser".equalsIgnoreCase(authentication.getName())) {
            throw new AccessDeniedException("Autenticación requerida.");
        }
        return authentication.getName();
    }
}

package com.proyecto.servicios.controller;

import com.proyecto.servicios.dto.TotpCodigoRequestDTO;
import com.proyecto.servicios.dto.TotpConfiguracionResponseDTO;
import com.proyecto.servicios.model.GenericResponse;
import com.proyecto.servicios.service.TotpUsuarioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Vinculación de Google Authenticator (TOTP). Requiere JWT: el usuario primero inicia sesión
 * con correo y contraseña, configura y activa el TOTP, y desde entonces el login pide el código.
 */
@RestController
@RequestMapping("/api/v1/usuarios/totp")
@RequiredArgsConstructor
@Tag(name = "Google Authenticator (TOTP)", description = "Vincular, activar y desactivar Google Authenticator para el login")
public class TotpController {

    private final TotpUsuarioService totpUsuarioService;

    @Operation(summary = "Configurar Google Authenticator",
            description = "Genera un secreto nuevo y devuelve el QR (data URI PNG) y la clave para captura manual. "
                    + "Queda pendiente hasta confirmarlo con /activar.")
    @PostMapping(value = "/configurar", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<GenericResponse> configurar(Authentication authentication) {
        TotpConfiguracionResponseDTO dto = totpUsuarioService.configurar(usuario(authentication));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(respuesta("Escanee el código QR con Google Authenticator y confirme con /activar.", dto));
    }

    @Operation(summary = "QR pendiente (imagen PNG)", description = "Imagen PNG del QR de la vinculación pendiente.")
    @GetMapping(value = "/qr", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> qr(Authentication authentication) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.IMAGE_PNG)
                .body(totpUsuarioService.obtenerQrPendiente(usuario(authentication)));
    }

    @Operation(summary = "Activar Google Authenticator", description = "Confirma la vinculación con el código de 6 dígitos de la app.")
    @PostMapping(value = "/activar", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<GenericResponse> activar(@Valid @RequestBody TotpCodigoRequestDTO request,
                                                   Authentication authentication) {
        totpUsuarioService.activar(usuario(authentication), request.getCodigo());
        return ResponseEntity.ok(respuesta("Google Authenticator activado. A partir de ahora el login requiere codigoTotp.",
                Map.of("habilitado", true)));
    }

    @Operation(summary = "Desactivar Google Authenticator", description = "Requiere un código válido de la app.")
    @PostMapping(value = "/desactivar", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<GenericResponse> desactivar(@Valid @RequestBody TotpCodigoRequestDTO request,
                                                      Authentication authentication) {
        totpUsuarioService.desactivar(usuario(authentication), request.getCodigo());
        return ResponseEntity.ok(respuesta("Google Authenticator desactivado.", Map.of("habilitado", false)));
    }

    @Operation(summary = "Estado de Google Authenticator")
    @GetMapping(value = "/estado", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<GenericResponse> estado(Authentication authentication) {
        boolean habilitado = totpUsuarioService.estaHabilitado(usuario(authentication));
        return ResponseEntity.ok(respuesta(habilitado ? "Google Authenticator activo." : "Google Authenticator inactivo.",
                Map.of("habilitado", habilitado)));
    }

    private static GenericResponse respuesta(String mensaje, Object data) {
        return GenericResponse.builder().codigo(0).mensaje(mensaje).data(data).build();
    }

    private static String usuario(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()
                || "anonymousUser".equalsIgnoreCase(authentication.getName())) {
            throw new AccessDeniedException("Autenticación requerida.");
        }
        return authentication.getName();
    }
}

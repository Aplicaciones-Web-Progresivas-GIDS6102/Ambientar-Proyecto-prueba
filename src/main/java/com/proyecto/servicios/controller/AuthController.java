package com.proyecto.servicios.controller;

import com.proyecto.servicios.dto.AuthResponseDTO;
import com.proyecto.servicios.dto.DosFactoresRequestDTO;
import com.proyecto.servicios.dto.TotpConfiguracionResponseDTO;
import com.proyecto.servicios.model.GenericResponse;
import com.proyecto.servicios.service.DosFactoresService;
import org.springframework.http.CacheControl;
import com.proyecto.servicios.dto.LoginRequestDTO;
import com.proyecto.servicios.dto.RegisterRequestDTO;
import com.proyecto.servicios.dto.UsuarioResponseDTO;
import com.proyecto.servicios.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controlador REST para operaciones de autenticación de usuarios y obtención de JWT.
 */
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
@Tag(name = "Autenticación", description = "Endpoints para inicio de sesión, registro de usuarios y generación de JWT")
public class AuthController {

    private final AuthService authService;
    private final DosFactoresService dosFactoresService;

    @Operation(summary = "Iniciar Sesión (primer factor)",
            description = "Valida correo y contraseña. Nunca entrega el token de acceso solo con la contraseña: devuelve "
                    + "estado SEGUNDO_FACTOR_REQUERIDO o CONFIGURACION_2FA_REQUERIDA con un tokenPendiente. "
                    + "Solo si el usuario tiene Google Authenticator y envía codigoTotp válido devuelve AUTENTICADO con el token.")
    @PostMapping(value = "/login", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AuthResponseDTO> login(@Valid @RequestBody LoginRequestDTO request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @Operation(summary = "Registrar Usuario", description = "Asocia credenciales de usuario a un cliente registrado previamente.")
    @PostMapping(value = "/register", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<UsuarioResponseDTO> register(@Valid @RequestBody RegisterRequestDTO request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @Operation(summary = "Enviar código de verificación por correo",
            description = "Envía (o reenvía) el código de 6 dígitos al correo del usuario para el tokenPendiente. Reenvío cada 30 s, máximo 5 cada 15 min.")
    @PostMapping(value = "/2fa/correo/enviar", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AuthResponseDTO> enviarCodigoCorreo(@RequestBody DosFactoresRequestDTO request) {
        return ResponseEntity.ok(dosFactoresService.enviarCodigoCorreo(request.getTokenPendiente()));
    }

    @Operation(summary = "Verificar segundo factor",
            description = "Valida el código TOTP o del correo para el tokenPendiente. Si es correcto devuelve estado AUTENTICADO con el token de acceso.")
    @PostMapping(value = "/2fa/verificar", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AuthResponseDTO> verificar(@Valid @RequestBody DosFactoresRequestDTO request) {
        return ResponseEntity.ok(dosFactoresService.verificar(request));
    }

    @Operation(summary = "Configuración obligatoria: generar QR de Google Authenticator",
            description = "Solo para usuarios sin segundo factor (CONFIGURACION_2FA_REQUERIDA).")
    @PostMapping(value = "/2fa/totp/configurar", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<GenericResponse> configurarTotp(@RequestBody DosFactoresRequestDTO request) {
        TotpConfiguracionResponseDTO dto = dosFactoresService.configurarTotp(request.getTokenPendiente());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(GenericResponse.builder().codigo(0)
                        .mensaje("Escanee el código QR con Google Authenticator y confirme con /auth/2fa/activar.")
                        .data(dto).build());
    }

    @Operation(summary = "Configuración obligatoria: activar el segundo factor",
            description = "metodo=EMAIL con el código del correo, o metodo=TOTP con el código de la app y codigoCorreo. "
                    + "Si es correcto activa el método y devuelve AUTENTICADO con el token de acceso.")
    @PostMapping(value = "/2fa/activar", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AuthResponseDTO> activar(@Valid @RequestBody DosFactoresRequestDTO request) {
        return ResponseEntity.ok(dosFactoresService.activar(request));
    }
}

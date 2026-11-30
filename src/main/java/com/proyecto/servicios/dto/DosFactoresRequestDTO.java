package com.proyecto.servicios.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.*;

/**
 * Solicitud de los pasos del segundo factor en el inicio de sesión (/auth/2fa/*).
 * tokenPendiente es el token temporal que devuelve /auth/login cuando falta el segundo factor; no da acceso a la API.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DosFactoresRequestDTO {

    @NotBlank(message = "El token de verificación pendiente es obligatorio. Inicie sesión de nuevo.")
    @ToString.Exclude
    private String tokenPendiente;

    /** TOTP (Google Authenticator) o EMAIL (código por correo). */
    @Pattern(regexp = "^(TOTP|EMAIL)$", message = "El método debe ser TOTP o EMAIL.")
    private String metodo;

    /** Código de 6 dígitos del método elegido. */
    @Pattern(regexp = "^\\d{6}$", message = "El código debe tener exactamente 6 dígitos.")
    @ToString.Exclude
    private String codigo;

    /** Código enviado al correo; obligatorio al activar Google Authenticator antes del primer acceso. */
    @Pattern(regexp = "^\\d{6}$", message = "El código del correo debe tener exactamente 6 dígitos.")
    @ToString.Exclude
    private String codigoCorreo;
}

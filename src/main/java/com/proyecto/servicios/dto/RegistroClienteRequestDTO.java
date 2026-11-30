package com.proyecto.servicios.dto;

import com.proyecto.servicios.security.ContrasenaSegura;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Solicitud única del registro integral: datos del cliente (personales, domicilio, información laboral)
 * y credenciales de acceso. Se procesa en una sola transacción.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegistroClienteRequestDTO {

    @NotNull(message = "Los datos del cliente son obligatorios.")
    @Valid
    private ClienteRequestDTO cliente;

    @NotNull(message = "Las credenciales de acceso son obligatorias.")
    @Valid
    private CredencialesDTO credenciales;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CredencialesDTO {

        @NotBlank(message = "El nombre de usuario es obligatorio.")
        @Size(min = 4, max = 50, message = "El nombre de usuario debe tener entre 4 y 50 caracteres.")
        @Pattern(regexp = "^[A-Za-z0-9._-]+$", message = "El nombre de usuario solo admite letras, números, punto, guion y guion bajo, sin espacios.")
        private String username;

        @NotBlank(message = "La contraseña es obligatoria.")
        @Size(max = 100, message = "La contraseña no debe superar 100 caracteres.")
        @ContrasenaSegura
        private String password;

        @NotBlank(message = "La confirmación de la contraseña es obligatoria.")
        private String confirmacionPassword;
    }
}

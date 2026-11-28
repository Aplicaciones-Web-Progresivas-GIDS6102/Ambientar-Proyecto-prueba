package com.proyecto.servicios.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.ToString;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoginRequestDTO {

    @NotBlank(message = "El correo electrónico es obligatorio.")
    @Size(max = 100, message = "El correo electrónico no puede exceder 100 caracteres.")
    @JsonAlias("username") // Compatibilidad: clientes que aún envían la clave "username" con el correo como valor
    private String correo;

    @NotBlank(message = "La contraseña es obligatoria.")
    private String password;

    /** Código de 6 dígitos de Google Authenticator. Obligatorio solo si el usuario tiene TOTP activo. */
    @Pattern(regexp = "^\\d{6}$", message = "El código de Google Authenticator debe tener 6 dígitos.")
    @ToString.Exclude
    private String codigoTotp;
}

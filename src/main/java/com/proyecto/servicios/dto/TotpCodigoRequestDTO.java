package com.proyecto.servicios.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TotpCodigoRequestDTO {

    @NotBlank(message = "El código de Google Authenticator es obligatorio.")
    @Pattern(regexp = "^\\d{6}$", message = "El código de Google Authenticator debe tener 6 dígitos.")
    @Schema(description = "Código de 6 dígitos mostrado en Google Authenticator", example = "123456")
    @ToString.Exclude
    private String codigo;
}

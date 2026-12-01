package com.proyecto.servicios.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Correo a verificar durante el registro (mismas reglas de formato que ClienteRequestDTO). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CorreoDisponibilidadRequestDTO {

    @NotBlank(message = "El correo electrónico es obligatorio.")
    @Email(message = "El correo electrónico debe ser una dirección válida.")
    @Pattern(regexp = "^[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}$",
            message = "El correo electrónico debe tener el formato usuario@dominio.ext.")
    @Size(max = 100, message = "El correo electrónico no puede exceder 100 caracteres.")
    private String correo;
}

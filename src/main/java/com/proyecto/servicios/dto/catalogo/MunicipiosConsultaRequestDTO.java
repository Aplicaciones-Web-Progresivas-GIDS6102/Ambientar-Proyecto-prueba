package com.proyecto.servicios.dto.catalogo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MunicipiosConsultaRequestDTO {

    @NotBlank(message = "El estado es obligatorio.")
    @Pattern(regexp = "^[A-Za-z]{2}$", message = "La clave del estado debe tener 2 letras (clave RENAPO).")
    private String claveEntidad;
}

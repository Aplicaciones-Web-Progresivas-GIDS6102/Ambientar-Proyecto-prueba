package com.proyecto.servicios.dto.catalogo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProfesionDTO {
    private String clave;
    private String nombre;
    private String divisionClave;
    private String divisionNombre;
    private String fuente;
}

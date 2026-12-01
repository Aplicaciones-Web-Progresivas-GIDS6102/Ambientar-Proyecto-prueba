package com.proyecto.servicios.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Solo indica si el correo se puede usar; nunca expone datos del cliente que ya lo tiene. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CorreoDisponibilidadResponseDTO {
    private boolean disponible;
}

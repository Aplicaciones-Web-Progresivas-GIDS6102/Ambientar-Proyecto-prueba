package com.proyecto.servicios.dto.catalogo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RangoSalarialDTO {
    private String clave;
    private String descripcion;
    private BigDecimal montoMinimo;
    /** Nulo cuando el rango no tiene límite superior. */
    private BigDecimal montoMaximo;
}

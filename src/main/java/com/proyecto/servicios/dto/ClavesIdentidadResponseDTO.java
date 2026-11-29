package com.proyecto.servicios.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * CURP y RFC calculados por algoritmo. {@code validadaOficialmente} siempre es false porque el sistema
 * no tiene acceso a un servicio oficial de RENAPO ni del SAT para confirmarlas.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClavesIdentidadResponseDTO {
    public static final String ORIGEN_CALCULADA = "CALCULADA_POR_ALGORITMO";

    private String curp;
    private String rfc;
    private String origen;
    private boolean validadaOficialmente;
    private String advertencia;
}

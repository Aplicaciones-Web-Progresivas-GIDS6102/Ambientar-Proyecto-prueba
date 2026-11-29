package com.proyecto.servicios.service;

import com.proyecto.servicios.dto.ClavesIdentidadRequestDTO;
import com.proyecto.servicios.dto.ClavesIdentidadResponseDTO;

/**
 * Cálculo y verificación de coherencia de CURP (RENAPO) y RFC de persona física (SAT).
 */
public interface ClaveIdentidadService {

    ClavesIdentidadResponseDTO calcular(ClavesIdentidadRequestDTO datos);

    String calcularCurp(ClavesIdentidadRequestDTO datos);

    String calcularRfc(ClavesIdentidadRequestDTO datos);

    /**
     * Lanza ValidacionNegocioException si la CURP o el RFC no corresponden a los datos de origen
     * (se comparan las 16 primeras posiciones de la CURP y las 10 primeras del RFC, y los dígitos verificadores).
     */
    void validarCoherencia(String curp, String rfc, ClavesIdentidadRequestDTO datos);
}

package com.proyecto.servicios.dto.catalogo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Municipio o alcaldía de una entidad federativa (clave geoestadística del INEGI y nombre oficial). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MunicipioDTO {
    private String clave;
    private String nombre;
}

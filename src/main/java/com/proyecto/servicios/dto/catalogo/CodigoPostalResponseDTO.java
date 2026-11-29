package com.proyecto.servicios.dto.catalogo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Resultado de la consulta de un código postal en el catálogo SEPOMEX.
 * SEPOMEX no publica un campo "localidad" independiente: se informa la ciudad cuando existe.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CodigoPostalResponseDTO {
    private String codigoPostal;
    private String estado;
    private String municipio;
    private String ciudad;
    private List<ColoniaDTO> colonias;
    private String fuente;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ColoniaDTO {
        private String nombre;
        private String tipoAsentamiento;
        private String zona;
    }
}

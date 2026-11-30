package com.proyecto.servicios.entity.catalogo;

import jakarta.persistence.*;
import lombok.*;

/**
 * Municipio o alcaldía del Catálogo Único de Claves Geoestadísticas del INEGI, tabla 'catalogo_municipios'.
 * clave_entidad es la clave RENAPO de dos letras (enum EntidadFederativa).
 */
@Entity
@Table(name = "catalogo_municipios")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CatalogoMunicipio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "clave_entidad", nullable = false, length = 2)
    private String claveEntidad;

    @Column(name = "clave_inegi", nullable = false, length = 5, unique = true)
    private String claveInegi;

    @Column(name = "nombre", nullable = false, length = 150)
    private String nombre;
}

package com.proyecto.servicios.entity.catalogo;

import jakarta.persistence.*;
import lombok.*;

/**
 * Asentamiento del Catálogo Nacional de Códigos Postales de SEPOMEX (Correos de México),
 * tabla 'codigos_postales'. Un código postal puede tener varios asentamientos (colonias).
 */
@Entity
@Table(name = "codigos_postales")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CodigoPostal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "codigo_postal", nullable = false, length = 5)
    private String codigoPostal;

    @Column(name = "asentamiento", nullable = false)
    private String asentamiento;

    @Column(name = "tipo_asentamiento", length = 100)
    private String tipoAsentamiento;

    @Column(name = "municipio", nullable = false)
    private String municipio;

    @Column(name = "estado", nullable = false)
    private String estado;

    @Column(name = "ciudad")
    private String ciudad;

    @Column(name = "zona", length = 50)
    private String zona;

    @Column(name = "clave_estado", length = 5)
    private String claveEstado;

    @Column(name = "clave_municipio", length = 5)
    private String claveMunicipio;

    @Column(name = "id_asentamiento", length = 10)
    private String idAsentamiento;
}

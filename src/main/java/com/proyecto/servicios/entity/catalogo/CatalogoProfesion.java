package com.proyecto.servicios.entity.catalogo;

import jakarta.persistence.*;
import lombok.*;

/**
 * Profesión / ocupación del catálogo INEGI SINCO 2019 (grupos principales), tabla 'catalogo_profesiones'.
 */
@Entity
@Table(name = "catalogo_profesiones")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CatalogoProfesion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "clave", nullable = false, unique = true, length = 10)
    private String clave;

    @Column(name = "nombre", nullable = false, length = 200)
    private String nombre;

    @Column(name = "division_clave", nullable = false, length = 2)
    private String divisionClave;

    @Column(name = "division_nombre", nullable = false, length = 200)
    private String divisionNombre;

    @Column(name = "fuente", nullable = false, length = 100)
    private String fuente;

    @Column(name = "orden", nullable = false)
    private Integer orden;

    @Column(name = "activo", nullable = false)
    private Boolean activo;
}

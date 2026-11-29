package com.proyecto.servicios.entity.catalogo;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

/**
 * Rango del tabulador salarial (ingreso mensual en MXN), tabla 'catalogo_rangos_salariales'.
 * montoMaximo nulo significa "sin límite superior".
 */
@Entity
@Table(name = "catalogo_rangos_salariales")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RangoSalarial {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "clave", nullable = false, unique = true, length = 20)
    private String clave;

    @Column(name = "descripcion", nullable = false, length = 100)
    private String descripcion;

    @Column(name = "monto_minimo", nullable = false, precision = 15, scale = 2)
    private BigDecimal montoMinimo;

    @Column(name = "monto_maximo", precision = 15, scale = 2)
    private BigDecimal montoMaximo;

    @Column(name = "orden", nullable = false)
    private Integer orden;

    @Column(name = "activo", nullable = false)
    private Boolean activo;

    /**
     * Indica si un ingreso mensual cae dentro del rango (límites inclusivos).
     */
    public boolean contiene(BigDecimal monto) {
        if (monto == null || montoMinimo == null) {
            return false;
        }
        boolean sobreMinimo = monto.compareTo(montoMinimo) >= 0;
        boolean bajoMaximo = montoMaximo == null || monto.compareTo(montoMaximo) <= 0;
        return sobreMinimo && bajoMaximo;
    }
}

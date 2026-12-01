package com.proyecto.servicios.entity.gestopago;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.Builder;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Registro de una transacción de pago de servicio GestoPago.
 * Almacena el UPC generado y el estado para correlación con confirmTx.
 */
@Entity
@Table(name = "gestopago_transacciones")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GestoPagoTransaccion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "cuenta_id", nullable = false)
    private Long cuentaId;

    @Column(name = "cliente_id", nullable = false)
    private Long clienteId;

    @Column(name = "id_servicio", nullable = false, length = 50)
    private String idServicio;

    @Column(name = "id_producto", nullable = false, length = 50)
    private String idProducto;

    @Column(name = "monto", nullable = false, precision = 15, scale = 2)
    private BigDecimal monto;

    @Column(name = "moneda", nullable = false, length = 10)
    private String moneda;

    @Column(name = "telefono", length = 20)
    private String telefono;

    @Column(name = "referencia", length = 50)
    private String referencia;

    @Column(name = "upc", nullable = false, unique = true, length = 100)
    private String upc;

    @Column(name = "estado", nullable = false, length = 30)
    private String estado;

    @Column(name = "codigo_respuesta", length = 10)
    private String codigoRespuesta;

    /** Número de autorización tal como lo envía GestoPago; nulo si el proveedor no lo envió. */
    @Column(name = "num_autorizacion", length = 50)
    private String numAutorizacion;

    @Column(name = "mensaje_respuesta", columnDefinition = "TEXT")
    private String mensajeRespuesta;

    /** Validación de origen de GestoPago (getProductList.do) vigente al realizar la operación. */
    @Column(name = "validacion_codigo", length = 10)
    private String validacionCodigo;

    @Column(name = "validacion_valida")
    private Boolean validacionValida;

    @Column(name = "validacion_completada")
    private Boolean validacionCompletada;

    @Column(name = "validacion_mensaje", length = 255)
    private String validacionMensaje;

    /** NUM_AUTORIZACION de la validación de origen, tal como llegó ('-1' = sin autorización). */
    @Column(name = "validacion_num_autorizacion", length = 50)
    private String validacionNumAutorizacion;

    @Column(name = "validacion_id_distribuidor", length = 20)
    private String validacionIdDistribuidor;

    @Column(name = "validacion_dispositivo", length = 50)
    private String validacionDispositivo;

    @Column(name = "validacion_ip", length = 45)
    private String validacionIp;

    @Column(name = "validacion_fecha")
    private LocalDateTime validacionFecha;

    @Column(name = "fecha_creacion", nullable = false, updatable = false)
    private LocalDateTime fechaCreacion;

    @Column(name = "fecha_actualizacion", nullable = false)
    private LocalDateTime fechaActualizacion;

    @PrePersist
    void onCreate() {
        fechaCreacion = LocalDateTime.now();
        fechaActualizacion = LocalDateTime.now();
        if (estado == null) estado = "PENDIENTE";
        if (moneda == null) moneda = "MXN";
    }

    @PreUpdate
    void onUpdate() {
        fechaActualizacion = LocalDateTime.now();
    }
}

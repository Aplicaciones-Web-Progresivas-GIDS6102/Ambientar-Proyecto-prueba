package com.proyecto.servicios.entity.gestopago;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Validación de origen recibida de GestoPago en getProductList.do. Solo datos de negocio: nunca IPs,
 * dispositivo ni tokens.
 */
@Entity
@Table(name = "gestopago_validaciones_servicio")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GestoPagoValidacionServicio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "codigo_respuesta", length = 10)
    private String codigoRespuesta;

    @Column(name = "validacion_completada")
    private Boolean validacionCompletada;

    @Column(name = "valido")
    private Boolean valido;

    @Column(name = "mensaje", length = 255)
    private String mensaje;

    /** Tal como lo envía GestoPago ('-1' = sin autorización). Nunca se presenta como autorización. */
    @Column(name = "num_autorizacion", length = 50)
    private String numAutorizacion;

    @Column(name = "id_distribuidor", length = 20)
    private String idDistribuidor;

    /** codigoDispositivo de la respuesta (identifica nuestro equipo ante GestoPago). */
    @Column(name = "codigo_dispositivo", length = 50)
    private String codigoDispositivo;

    /** IP desde la que GestoPago vio la solicitud (la de nuestro servidor); nunca la lista de IP autorizadas. */
    @Column(name = "ip_origen", length = 45)
    private String ipOrigen;

    @Column(name = "fecha_consulta", nullable = false)
    private LocalDateTime fechaConsulta;
}

package com.proyecto.servicios.model.gestopago;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.proyecto.servicios.enums.EstadoPagoServicio;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Resultado interno de un pago de servicio. Solo APLICADO indica pago confirmado por el proveedor.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PagoServicioResponse {
    private EstadoPagoServicio estado;
    private String upc;
    private String idServicio;
    private String idProducto;
    private BigDecimal monto;
    private String mensaje;
    /** Código funcional tal como lo devolvió GestoPago (p. ej. '01', '82'). */
    private String codigoProveedor;
    /** Número de autorización solo si GestoPago envió uno real (nunca se genera localmente). */
    private String numAutorizacion;
    private java.time.LocalDateTime fechaOperacion;
    /** Presente solo cuando la operación fue rechazada: comprobante de pago no válido. */
    private ComprobantePagoDTO comprobante;
    /** Validación de origen de GestoPago asociada a la operación (código y resultado reales del proveedor). */
    private ValidacionServicioDTO validacionServicio;
    /** En operaciones no realizadas: true si el correo con la explicación fue aceptado por el proveedor de correo. */
    private Boolean correoExplicacionEnviado;
    /** Correo (enmascarado) al que se envió la explicación. */
    private String correoEnmascarado;
}

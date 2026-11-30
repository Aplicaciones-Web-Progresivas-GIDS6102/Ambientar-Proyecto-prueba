package com.proyecto.servicios.model.gestopago;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Comprobante de una operación NO aplicada (rechazada por GestoPago, p. ej. código '01').
 * Solo contiene datos reales: el UPC de nuestro sistema, la fecha de la respuesta, el resultado y el texto
 * que devolvió GestoPago, y el número de autorización únicamente si el proveedor lo envió.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ComprobantePagoDTO {
    public static final String TIPO_PAGO_NO_VALIDO = "PAGO_NO_VALIDO";
    public static final String LEYENDA_PAGO_NO_VALIDO = "PAGO NO VÁLIDO: la operación fue rechazada por GestoPago. "
            + "No se realizó ningún cargo a su cuenta y este comprobante no ampara un pago.";

    private String tipo;
    private String upc;
    private LocalDateTime fechaHora;
    private String numAutorizacion;
    private String resultado;
    private String codigoProveedor;
    private String mensajeProveedor;
    private String idServicio;
    private String idProducto;
    /** Compañía y paquete tal como están en el catálogo de GestoPago (p. ej. "ABIB — ABIB 100"). */
    private String producto;
    /** Leyenda del producto en el catálogo de GestoPago (instrucciones de soporte para el cliente). */
    private String leyendaProducto;
    private BigDecimal monto;
    private String moneda;
    private String leyenda;
    /** Información de validación del servicio (código de respuesta y resultado de GestoPago). */
    private ValidacionServicioDTO validacionServicio;
}

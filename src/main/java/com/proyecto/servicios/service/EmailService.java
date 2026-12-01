package com.proyecto.servicios.service;

import java.math.BigDecimal;

/**
 * Servicio de envío de notificaciones y códigos de seguridad por correo electrónico.
 */
/**
 * Las implementaciones lanzan {@link com.proyecto.servicios.exception.CorreoNoEnviadoException} si el proveedor no
 * confirma el envío; nunca deben simular un envío exitoso.
 */
public interface EmailService {

    /**
     * Envía el código OTP para autorización de pago de servicio al correo del cliente.
     *
     * @param destinatario    correo electrónico del cliente.
     * @param nombreCliente   nombre o titular de la cuenta.
     * @param codigoOtp       código OTP de 6 dígitos generado.
     * @param idServicio      identificador del servicio.
     * @param idProducto      identificador del producto.
     * @param monto           monto del pago.
     * @param vigenciaMinutos tiempo de vigencia en minutos.
     */
    void enviarOtpPago(String destinatario, String nombreCliente, String codigoOtp,
                       String idServicio, String idProducto, BigDecimal monto, int vigenciaMinutos);

    /**
     * Envía un código de seguridad que no corresponde a un pago (inicio de sesión o activación del 2FA por correo).
     *
     * @param accion      qué autoriza el código, p. ej. "iniciar sesión".
     * @param descripcion texto de la fila "Operación" del correo.
     */
    void enviarCodigoSeguridad(String destinatario, String nombreCliente, String codigo, String accion,
                               String descripcion, int vigenciaMinutos, int maxIntentos);

    /**
     * Envía el correo que explica que una operación NO se pudo realizar, con la respuesta de GestoPago desglosada.
     * El nombre del banco lo toma la implementación (nombre del remitente).
     */
    void enviarPagoNoRealizado(String destinatario, PagoNoRealizadoCorreoPlantilla.Datos datos);
}

package com.proyecto.servicios.service;

import com.proyecto.servicios.entity.gestopago.GestoPagoValidacionServicio;
import com.proyecto.servicios.model.gestopago.GestoPagoProductXmlResponse;
import com.proyecto.servicios.model.gestopago.PagoServicioResponse;

/**
 * Guarda la validación de origen que devuelve GestoPago en getProductList.do y la vincula a cada transacción,
 * para mostrarla en el comprobante con el UPC y la fecha de la operación original.
 */
public interface ValidacionServicioGestoPagoService {

    /**
     * Consulta ahora mismo la validación de origen en GestoPago (getProductList.do) y la guarda. Vacío si GestoPago
     * no responde: nunca se sustituye por una validación anterior.
     */
    java.util.Optional<GestoPagoValidacionServicio> validarOrigen();

    /** Copia la validación a la transacción para que el comprobante la muestre sin volver a consultar. */
    void vincular(com.proyecto.servicios.entity.gestopago.GestoPagoTransaccion tx, GestoPagoValidacionServicio validacion);

    /** Extrae y guarda la validación de la respuesta (null si la respuesta no trae datos de validación). */
    GestoPagoValidacionServicio registrar(GestoPagoProductXmlResponse respuesta);

    /**
     * Vincula a la transacción (por UPC) la última validación registrada, si aún no tiene una, y completa la
     * respuesta y su comprobante con esa validación y con la fecha original de la operación.
     */
    void adjuntar(PagoServicioResponse respuesta);
}

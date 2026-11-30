package com.proyecto.servicios.service;

import com.proyecto.servicios.entity.gestopago.GestoPagoValidacionServicio;
import com.proyecto.servicios.model.gestopago.GestoPagoProductXmlResponse;
import com.proyecto.servicios.model.gestopago.PagoServicioResponse;

/**
 * Guarda la validación de origen que devuelve GestoPago en getProductList.do y la vincula a cada transacción,
 * para mostrarla en el comprobante con el UPC y la fecha de la operación original.
 */
public interface ValidacionServicioGestoPagoService {

    /** Extrae y guarda la validación de la respuesta (null si la respuesta no trae datos de validación). */
    GestoPagoValidacionServicio registrar(GestoPagoProductXmlResponse respuesta);

    /**
     * Vincula a la transacción (por UPC) la última validación registrada, si aún no tiene una, y completa la
     * respuesta y su comprobante con esa validación y con la fecha original de la operación.
     */
    void adjuntar(PagoServicioResponse respuesta);
}

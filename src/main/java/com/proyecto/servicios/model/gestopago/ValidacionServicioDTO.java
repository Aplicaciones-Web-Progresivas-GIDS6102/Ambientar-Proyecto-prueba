package com.proyecto.servicios.model.gestopago;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Información de validación del servicio para el comprobante: el código y el resultado que respondió GestoPago
 * (getProductList.do) al realizar la operación. Es la validación de origen, no el resultado del pago.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ValidacionServicioDTO {
    public static final String RESULTADO_VALIDADO = "Validado";
    public static final String RESULTADO_NO_VALIDADO = "No validado";
    public static final String LEYENDA = "La respuesta del servicio Gesto Pago fue recibida y procesada. "
            + "El resultado de validación corresponde a la respuesta proporcionada por el proveedor.";

    /** CODIGO del proveedor (p. ej. "05"). */
    private String codigoRespuesta;
    /** "Validado" si isValid=true; "No validado" en cualquier otro caso. */
    private String resultado;
    private Boolean validacionCompletada;
    /** Valor isValid tal como lo respondió GestoPago (false cuando la IP no está autorizada; no es un error del pago). */
    @com.fasterxml.jackson.annotation.JsonProperty("isValid")
    private Boolean valido;
    /** Mensaje de GestoPago, campo message (p. ej. "Origen Valido"). */
    private String mensajeProveedor;
    /**
     * NUM_AUTORIZACION tal como lo envió GestoPago en la validación de origen (p. ej. "-1"). Se muestra como dato
     * del proveedor; no es una autorización del pago.
     */
    private String numAutorizacion;
    /** idDistribuidor de la respuesta de GestoPago. */
    private String idDistribuidor;
    /** codigoDispositivo de la respuesta. */
    private String codigoDispositivo;
    /** IP desde la que GestoPago vio la solicitud; no incluye la lista de IP autorizadas. */
    private String ipOrigen;
    private LocalDateTime fechaConsulta;
    private String leyenda;
}

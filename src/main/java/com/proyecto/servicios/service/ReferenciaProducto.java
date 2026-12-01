package com.proyecto.servicios.service;

import com.proyecto.servicios.entity.gestopago.GestoPagoProducto;
import com.proyecto.servicios.exception.ValidacionNegocioException;
import org.springframework.util.StringUtils;

import java.util.Locale;

/**
 * Regla del dato que identifica la operación según el tipo de producto del catálogo de GestoPago.
 *
 * <p>Los productos con {@code tipoReferencia} «a» o «t» (recargas y paquetes de Telcel, Movistar, Unefon, AT&amp;T, MVNO...)
 * se pagan a un número telefónico: exactamente 10 dígitos, sin letras, espacios ni guiones. Los demás productos
 * (servicios, tags...) conservan la referencia alfanumérica de hasta 50 caracteres.
 */
public final class ReferenciaProducto {

    public static final int LONGITUD_TELEFONO = 10;

    private ReferenciaProducto() {
    }

    public static boolean requiereTelefono(GestoPagoProducto producto) {
        if (producto == null || producto.getTipoReferencia() == null) {
            return false;
        }
        String tipo = producto.getTipoReferencia().trim().toLowerCase(Locale.ROOT);
        return tipo.equals("a") || tipo.equals("t");
    }

    /** Lanza {@link ValidacionNegocioException} con un mensaje claro si el dato no corresponde al tipo de producto. */
    public static void validar(GestoPagoProducto producto, String telefono, String referencia) {
        if (!requiereTelefono(producto)) {
            return;
        }
        String valor = StringUtils.hasText(telefono) ? telefono.trim() : (referencia == null ? "" : referencia.trim());
        validarTelefono(valor);
        if (StringUtils.hasText(referencia) && !referencia.trim().equals(valor)) {
            throw new ValidacionNegocioException("La referencia debe ser el mismo número telefónico de 10 dígitos.");
        }
    }

    public static void validarTelefono(String valor) {
        if (valor == null || valor.isBlank()) {
            throw new ValidacionNegocioException("Captura el número telefónico de 10 dígitos.");
        }
        if (!valor.matches("\\d+")) {
            throw new ValidacionNegocioException(
                    "Este servicio es una recarga o plan de telefonía: el número solo admite dígitos (sin letras, espacios ni guiones).");
        }
        if (valor.length() != LONGITUD_TELEFONO) {
            throw new ValidacionNegocioException("Un teléfono tiene exactamente " + LONGITUD_TELEFONO
                    + " dígitos; capturaste " + valor.length() + ".");
        }
    }
}

package com.proyecto.servicios.service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Convierte el texto que devuelve GestoPago en un resumen apto para mostrar al usuario.
 *
 * <p>Cuando el origen no está autorizado, el proveedor responde con un mapa como
 * {@code {validationCompleted=false, codigoDispositivo=..., IP=..., isValid=false, validIPS=(83): [...], message=Origen Valido,
 * idDistribuidor=83}}. Solo se conservan {@code message}, {@code isValid} y {@code validationCompleted}; nunca se muestran
 * direcciones IP, listas de IP permitidas ni el código del dispositivo.
 */
public final class TextoProveedor {

    private static final int MAXIMO = 300;
    private static final Pattern IPV4 = Pattern.compile("\\[?\\b\\d{1,3}(?:\\.\\d{1,3}){3}\\b\\]?");

    private TextoProveedor() {
    }

    public static String valor(String texto, String campo, String patronValor) {
        Matcher m = Pattern.compile("(?:^|[{,\\s])" + Pattern.quote(campo) + "\\s*=\\s*" + patronValor).matcher(texto);
        if (!m.find()) {
            return null;
        }
        String valor = m.group(1).trim();
        return valor.isEmpty() ? null : valor;
    }

    /** Resumen seguro del texto del proveedor ({@code message: Origen Valido · isValid: false}). */
    public static String resumir(String texto) {
        if (texto == null || texto.isBlank()) {
            return "Sin descripción";
        }
        String message = valor(texto, "message", "([^,}]*)");
        String isValid = valor(texto, "isValid", "(true|false)");
        String completada = valor(texto, "validationCompleted", "(true|false)");
        if (message != null || isValid != null || completada != null) {
            List<String> partes = new ArrayList<>();
            if (message != null) {
                partes.add("message: " + message);
            }
            if (isValid != null) {
                partes.add("isValid: " + isValid);
            }
            if (completada != null) {
                partes.add("validationCompleted: " + completada);
            }
            return String.join(" · ", partes);
        }
        String limpio = IPV4.matcher(texto.trim()).replaceAll("[IP]");
        return limpio.length() > MAXIMO ? limpio.substring(0, MAXIMO) + "…" : limpio;
    }
}

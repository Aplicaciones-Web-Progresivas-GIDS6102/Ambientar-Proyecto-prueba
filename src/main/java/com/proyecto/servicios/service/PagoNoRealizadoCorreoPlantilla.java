package com.proyecto.servicios.service;

import com.proyecto.servicios.model.gestopago.ValidacionServicioDTO;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import static com.proyecto.servicios.service.OtpCorreoPlantilla.*;

/**
 * Correo que explica que una operación NO se pudo realizar (GestoPago rechazó el pago o su API no se pudo consumir),
 * con la respuesta del proveedor desglosada. No incluye la lista de IP autorizadas ni tokens: solo los campos de la
 * respuesta (NUM_AUTORIZACION, CODIGO, validationCompleted, isValid, message, idDistribuidor) y la IP y el
 * dispositivo desde los que se hizo la solicitud.
 */
public final class PagoNoRealizadoCorreoPlantilla {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final String ROJO = "#B91C1C";
    private static final String ROJO_FONDO = "#FEF2F2";

    private PagoNoRealizadoCorreoPlantilla() {
    }

    /**
     * @param operacion  compañía y paquete (p. ej. «Telcel — Paquetes Amigo»)
     * @param motivo     explicación en una frase de por qué no se pudo realizar
     * @param validacion respuesta de validación de origen de GestoPago (nulo si el rechazo fue por otro código)
     */
    public record Datos(String nombreCliente, String operacion, BigDecimal monto, String referencia, String upc,
                        LocalDateTime fechaHora, String motivo, ValidacionServicioDTO validacion,
                        String codigoProveedor, String mensajeProveedor, String nombreBanco) {
    }

    public static String asunto(Datos d) {
        return "No se pudo realizar tu operación - " + d.nombreBanco();
    }

    /** Filas del desglose de la respuesta de GestoPago (etiqueta, valor). */
    static List<String[]> detalle(Datos d) {
        List<String[]> filas = new ArrayList<>();
        ValidacionServicioDTO v = d.validacion();
        if (v != null) {
            filas.add(new String[]{"NUM_AUTORIZACION", v.getNumAutorizacion() != null ? v.getNumAutorizacion() : "Sin respuesta registrada"});
            filas.add(new String[]{"CODIGO", v.getCodigoRespuesta() != null ? v.getCodigoRespuesta() : "Sin respuesta registrada"});
            if (v.getValidacionCompletada() != null) {
                filas.add(new String[]{"validationCompleted", String.valueOf(v.getValidacionCompletada())});
            }
            if (v.getValido() != null) {
                filas.add(new String[]{"isValid", String.valueOf(v.getValido())});
            }
            filas.add(new String[]{"message", v.getMensajeProveedor() != null ? v.getMensajeProveedor() : "Sin respuesta registrada"});
            if (v.getIdDistribuidor() != null) {
                filas.add(new String[]{"idDistribuidor", v.getIdDistribuidor()});
            }
            if (v.getIpOrigen() != null) {
                filas.add(new String[]{"IP de origen de la solicitud", v.getIpOrigen()});
            }
            if (v.getCodigoDispositivo() != null) {
                filas.add(new String[]{"codigoDispositivo", v.getCodigoDispositivo()});
            }
        } else {
            filas.add(new String[]{"Código de GestoPago", d.codigoProveedor() != null ? d.codigoProveedor() : "No informado"});
            filas.add(new String[]{"Respuesta de GestoPago", d.mensajeProveedor() != null ? d.mensajeProveedor() : "Sin descripción"});
        }
        return filas;
    }

    public static String texto(Datos d) {
        StringBuilder sb = new StringBuilder();
        sb.append("Hola, ").append(nombre(d)).append(".\n\n")
                .append("No se pudo realizar tu operación.\n\n")
                .append("Operación: ").append(d.operacion()).append("\n")
                .append(d.monto() != null ? "Importe: " + importe(d.monto()) + "\n" : "")
                .append(d.referencia() != null ? "Referencia: " + d.referencia() + "\n" : "")
                .append("Folio: ").append(d.upc()).append("\n")
                .append(d.fechaHora() != null ? "Fecha: " + FECHA.format(d.fechaHora()) + "\n" : "")
                .append("\nMotivo: ").append(d.motivo()).append("\n\n")
                .append("Detalle de la respuesta de GestoPago:\n");
        for (String[] fila : detalle(d)) {
            sb.append("  ").append(fila[0]).append(": ").append(fila[1]).append("\n");
        }
        sb.append("\nNo se realizó ningún cargo ni descuento en tu cuenta.\n")
                .append("Puedes intentarlo de nuevo más tarde. Si el problema continúa, comunícate con soporte e indica el folio ")
                .append(d.upc()).append(".\n\n")
                .append("Atentamente,\n").append(d.nombreBanco());
        return sb.toString();
    }

    public static String html(Datos d) {
        String banco = escapar(d.nombreBanco());
        StringBuilder desglose = new StringBuilder();
        List<String[]> filas = detalle(d);
        for (int i = 0; i < filas.size(); i++) {
            boolean ultima = i == filas.size() - 1;
            String borde = ultima ? "" : "border-bottom:1px solid " + BORDE + ";";
            desglose.append("<tr><td style=\"padding:8px 14px;color:").append(TEXTO_SECUNDARIO).append(";width:44%;")
                    .append("font-family:Consolas,Menlo,Courier New,monospace;font-size:12.5px;").append(borde).append("\">")
                    .append(escapar(filas.get(i)[0])).append("</td><td style=\"padding:8px 14px;color:").append(TEXTO)
                    .append(";font-weight:600;font-family:Consolas,Menlo,Courier New,monospace;font-size:12.5px;")
                    .append(borde).append("\">").append(escapar(filas.get(i)[1])).append("</td></tr>");
        }
        return "<!DOCTYPE html><html lang=\"es\"><head><meta charset=\"UTF-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">"
                + "<title>" + escapar(asunto(d)) + "</title></head>"
                + "<body style=\"margin:0;padding:0;background-color:" + FONDO + ";\">"
                + "<div style=\"display:none;max-height:0;overflow:hidden;opacity:0;\">"
                + "No se realizó ningún cargo a tu cuenta. Folio " + escapar(d.upc()) + ".</div>"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" "
                + "style=\"background-color:" + FONDO + ";\"><tr><td align=\"center\" style=\"padding:32px 12px;\">"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" "
                + "style=\"max-width:560px;background-color:#FFFFFF;border-radius:14px;overflow:hidden;"
                + "border:1px solid " + BORDE + ";font-family:Segoe UI,Roboto,Helvetica,Arial,sans-serif;\">"

                // Encabezado
                + "<tr><td style=\"background-color:" + AZUL_MARINO + ";padding:24px 32px;\">"
                + "<span style=\"display:inline-block;width:34px;height:34px;line-height:34px;text-align:center;"
                + "border-radius:9px;background-color:" + TURQUESA + ";color:" + AZUL_MARINO + ";font-weight:800;"
                + "font-size:16px;vertical-align:middle;\">GP</span>"
                + "<span style=\"color:#FFFFFF;font-size:19px;font-weight:700;margin-left:10px;vertical-align:middle;\">"
                + banco + "</span></td></tr>"

                // Título
                + "<tr><td style=\"padding:32px 32px 8px 32px;color:" + TEXTO + ";\">"
                + "<p style=\"margin:0 0 6px 0;font-size:13px;font-weight:700;letter-spacing:1px;color:" + ROJO
                + ";text-transform:uppercase;\">Operación no realizada</p>"
                + "<h1 style=\"margin:0 0 14px 0;font-size:22px;line-height:1.3;color:" + TEXTO + ";\">"
                + "Hola, " + escapar(nombre(d)) + ". No se pudo realizar tu operación</h1>"
                + "<p style=\"margin:0 0 18px 0;font-size:15px;line-height:1.6;color:" + TEXTO_SECUNDARIO + ";\">"
                + "Intentamos procesar tu pago, pero no fue posible completarlo. "
                + "<strong style=\"color:" + TEXTO + ";\">No se realizó ningún cargo ni descuento en tu cuenta.</strong></p>"
                + "</td></tr>"

                // Resumen
                + "<tr><td style=\"padding:0 32px 8px 32px;\">"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" "
                + "style=\"border:1px solid " + BORDE + ";border-radius:10px;font-size:14px;\">"
                + fila("Operación", escapar(d.operacion()), true)
                + (d.monto() != null ? fila("Importe", escapar(importe(d.monto())), true) : "")
                + (d.referencia() != null ? fila("Referencia", escapar(d.referencia()), true) : "")
                + fila("Folio", "<strong>" + escapar(d.upc()) + "</strong>", d.fechaHora() != null)
                + (d.fechaHora() != null ? fila("Fecha", escapar(FECHA.format(d.fechaHora())), false) : "")
                + "</table></td></tr>"

                // Motivo
                + "<tr><td style=\"padding:16px 32px 8px 32px;\">"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" "
                + "style=\"background-color:" + ROJO_FONDO + ";border-left:4px solid " + ROJO + ";border-radius:8px;\">"
                + "<tr><td style=\"padding:14px 16px;font-size:14px;line-height:1.55;color:#7F1D1D;\">"
                + "<strong>Motivo.</strong> " + escapar(d.motivo()) + "</td></tr></table></td></tr>"

                // Desglose de la respuesta de GestoPago
                + "<tr><td style=\"padding:16px 32px 8px 32px;\">"
                + "<p style=\"margin:0 0 8px 0;font-size:13px;font-weight:700;color:" + AZUL_MARINO + ";\">"
                + "Detalle de la respuesta de GestoPago</p>"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" "
                + "style=\"border:1px solid " + BORDE + ";border-radius:10px;background-color:" + FONDO + ";\">"
                + desglose + "</table></td></tr>"

                // Qué hacer
                + "<tr><td style=\"padding:16px 32px 28px 32px;font-size:13.5px;line-height:1.6;color:" + TEXTO_SECUNDARIO + ";\">"
                + "Puedes intentarlo de nuevo más tarde. Si el problema continúa, comunícate con soporte e indica el folio "
                + "<strong style=\"color:" + TEXTO + ";\">" + escapar(d.upc()) + "</strong>.</td></tr>"

                // Pie
                + "<tr><td style=\"background-color:" + FONDO + ";padding:18px 32px;border-top:1px solid " + BORDE
                + ";font-size:11.5px;line-height:1.5;color:" + TEXTO_SECUNDARIO + ";text-align:center;\">"
                + "Este es un mensaje automático de " + banco + ". Por favor no respondas a este correo."
                + "</td></tr>"
                + "</table></td></tr></table></body></html>";
    }

    private static String nombre(Datos d) {
        return d.nombreCliente() == null || d.nombreCliente().isBlank() ? "cliente" : d.nombreCliente().trim();
    }
}

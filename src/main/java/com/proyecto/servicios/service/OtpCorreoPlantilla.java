package com.proyecto.servicios.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.Locale;

/**
 * Plantilla del correo con el código de verificación (2FA) para autorizar un pago.
 * Genera la versión HTML (tablas y estilos en línea, compatibles con Gmail, Outlook y clientes móviles)
 * y la versión de texto plano que acompaña al HTML para clientes que no lo muestran.
 */
public final class OtpCorreoPlantilla {

    private static final String AZUL_MARINO = "#142B4A";
    private static final String AZUL = "#1769AA";
    private static final String TURQUESA = "#19B6A4";
    private static final String FONDO = "#F5F7FA";
    private static final String TEXTO = "#202B3C";
    private static final String TEXTO_SECUNDARIO = "#5B6678";
    private static final String BORDE = "#E2E8F0";

    private OtpCorreoPlantilla() {
    }

    public static final String ACCION_PAGO = "autorizar tu pago";
    public static final String ACCION_INICIO_SESION = "iniciar sesión";
    public static final String ACCION_ACTIVAR_CORREO = "activar la verificación en dos pasos";

    /**
     * Datos que se muestran en el correo.
     *
     * @param accion qué autoriza el código (p. ej. "autorizar tu pago" o "iniciar sesión").
     * @param monto  importe de la operación; nulo cuando el código no corresponde a un pago.
     */
    public record Datos(String nombreCliente, String codigo, String descripcionOperacion,
                        BigDecimal monto, int vigenciaMinutos, int maxIntentos, String nombreBanco,
                        String accion) {

        /** Código para autorizar un pago (compatibilidad con el uso original). */
        public Datos(String nombreCliente, String codigo, String descripcionOperacion,
                     BigDecimal monto, int vigenciaMinutos, int maxIntentos, String nombreBanco) {
            this(nombreCliente, codigo, descripcionOperacion, monto, vigenciaMinutos, maxIntentos, nombreBanco,
                    ACCION_PAGO);
        }
    }

    public static String asunto(Datos d) {
        return "Tu código de verificación para " + d.accion() + " - " + d.nombreBanco();
    }

    public static String texto(Datos d) {
        return "Hola, " + nombre(d) + ".\n\n"
                + "Tu código de verificación para " + d.accion() + " es: " + d.codigo() + "\n\n"
                + "Operación: " + d.descripcionOperacion() + "\n"
                + (d.monto() != null ? "Importe: " + importe(d.monto()) + "\n" : "")
                + "\nEl código es de un solo uso, vence en " + d.vigenciaMinutos() + " minutos y admite "
                + d.maxIntentos() + " intentos.\n"
                + "Nunca compartas este código. " + d.nombreBanco() + " jamás te lo pedirá por teléfono, "
                + "mensaje o correo.\n"
                + "Si no fuiste tú, ignora este mensaje, cambia tu contraseña y comunícate con tu banco.\n\n"
                + "Atentamente,\n" + d.nombreBanco();
    }

    public static String html(Datos d) {
        String banco = escapar(d.nombreBanco());
        return "<!DOCTYPE html>"
                + "<html lang=\"es\"><head><meta charset=\"UTF-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">"
                + "<title>" + escapar(asunto(d)) + "</title></head>"
                + "<body style=\"margin:0;padding:0;background-color:" + FONDO + ";\">"
                // Texto de vista previa (se muestra junto al asunto en la bandeja de entrada)
                + "<div style=\"display:none;max-height:0;overflow:hidden;opacity:0;\">"
                + "Tu código para " + escapar(d.accion())
                + (d.monto() != null ? " de " + escapar(importe(d.monto())) : "")
                + " vence en " + d.vigenciaMinutos() + " minutos.</div>"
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

                // Cuerpo
                + "<tr><td style=\"padding:32px 32px 8px 32px;color:" + TEXTO + ";\">"
                + "<p style=\"margin:0 0 6px 0;font-size:13px;font-weight:700;letter-spacing:1px;color:" + AZUL
                + ";text-transform:uppercase;\">Verificación de seguridad</p>"
                + "<h1 style=\"margin:0 0 16px 0;font-size:22px;line-height:1.3;color:" + TEXTO + ";\">"
                + "Hola, " + escapar(nombre(d)) + "</h1>"
                + "<p style=\"margin:0 0 22px 0;font-size:15px;line-height:1.6;color:" + TEXTO_SECUNDARIO + ";\">"
                + "Usa este código para " + escapar(d.accion()) + ". Escríbelo en la pantalla de verificación.</p>"
                + "</td></tr>"

                // Código
                + "<tr><td align=\"center\" style=\"padding:0 32px;\">"
                + "<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" width=\"100%\" "
                + "style=\"background-color:#EAF3FC;border:2px dashed " + AZUL + ";border-radius:12px;\">"
                + "<tr><td align=\"center\" style=\"padding:20px 12px;\">"
                + "<p style=\"margin:0 0 6px 0;font-size:12px;color:" + TEXTO_SECUNDARIO + ";\">Tu código de verificación</p>"
                + "<p style=\"margin:0;font-family:Consolas,Menlo,Courier New,monospace;font-size:38px;font-weight:800;"
                + "letter-spacing:10px;color:" + AZUL_MARINO + ";\">" + escapar(d.codigo()) + "</p>"
                + "<p style=\"margin:8px 0 0 0;font-size:12px;color:" + TEXTO_SECUNDARIO + ";\">"
                + "Vence en <strong>" + d.vigenciaMinutos() + " minutos</strong> · "
                + d.maxIntentos() + " intentos · un solo uso</p>"
                + "</td></tr></table></td></tr>"

                // Detalle de la operación
                + "<tr><td style=\"padding:24px 32px 8px 32px;\">"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" "
                + "style=\"border:1px solid " + BORDE + ";border-radius:10px;font-size:14px;\">"
                + fila("Operación", escapar(d.descripcionOperacion()), d.monto() != null)
                + (d.monto() != null
                    ? fila("Importe", "<strong style=\"color:" + AZUL_MARINO + ";\">" + escapar(importe(d.monto()))
                        + "</strong>", false)
                    : "")
                + "</table></td></tr>"

                // Aviso de seguridad
                + "<tr><td style=\"padding:16px 32px 28px 32px;\">"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" "
                + "style=\"background-color:#FFFBEB;border-left:4px solid #D97706;border-radius:8px;\">"
                + "<tr><td style=\"padding:14px 16px;font-size:13px;line-height:1.55;color:#7A4A06;\">"
                + "<strong>Nunca compartas este código.</strong> " + banco + " jamás te lo pedirá por teléfono, "
                + "mensaje o correo. Si no fuiste tú, ignora este mensaje, cambia tu contraseña y comunícate con tu banco."
                + "</td></tr></table></td></tr>"

                // Pie
                + "<tr><td style=\"background-color:" + FONDO + ";padding:18px 32px;border-top:1px solid " + BORDE
                + ";font-size:11.5px;line-height:1.5;color:" + TEXTO_SECUNDARIO + ";text-align:center;\">"
                + "Este es un mensaje automático de " + banco + ". Por favor no respondas a este correo."
                + "</td></tr>"

                + "</table></td></tr></table></body></html>";
    }

    private static String fila(String etiqueta, String valorHtml, boolean conBorde) {
        String borde = conBorde ? "border-bottom:1px solid " + BORDE + ";" : "";
        return "<tr><td style=\"padding:12px 16px;color:" + TEXTO_SECUNDARIO + ";width:38%;" + borde + "\">"
                + etiqueta + "</td><td style=\"padding:12px 16px;color:" + TEXTO + ";font-weight:600;" + borde + "\">"
                + valorHtml + "</td></tr>";
    }

    private static String nombre(Datos d) {
        return d.nombreCliente() == null || d.nombreCliente().isBlank() ? "cliente" : d.nombreCliente().trim();
    }

    /** Formato de moneda mexicana: $1,250.00 MXN. */
    static String importe(BigDecimal monto) {
        if (monto == null) {
            return "No especificado";
        }
        NumberFormat formato = NumberFormat.getNumberInstance(Locale.US);
        formato.setMinimumFractionDigits(2);
        formato.setMaximumFractionDigits(2);
        return "$" + formato.format(monto.setScale(2, RoundingMode.HALF_UP)) + " MXN";
    }

    /** Escapa texto para insertarlo en HTML (evita inyección con nombres o descripciones). */
    static String escapar(String valor) {
        if (valor == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(valor.length());
        for (char c : valor.toCharArray()) {
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&#39;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }
}

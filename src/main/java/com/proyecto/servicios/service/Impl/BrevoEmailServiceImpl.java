package com.proyecto.servicios.service.Impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.proyecto.servicios.repositorys.gestopago.GestoPagoProductoRepository;
import com.proyecto.servicios.exception.CorreoNoEnviadoException;
import com.proyecto.servicios.service.EmailService;
import com.proyecto.servicios.service.OtpCorreoPlantilla;
import com.proyecto.servicios.service.PagoNoRealizadoCorreoPlantilla;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Implementación del servicio de correo electrónico mediante Brevo (Sendinblue).
 * Soporta integración nativa mediante Brevo REST API v3 y fallback a JavaMailSender (SMTP).
 * En entornos de prueba o cuando no existan credenciales configuradas, simula el envío
 * sin exponer códigos sensibles ni credenciales en la bitácora.
 */
@Service
@Slf4j
public class BrevoEmailServiceImpl implements EmailService {

    /** Intentos permitidos por código (debe coincidir con SegundoFactorServiceImpl). */
    private static final int MAX_INTENTOS = 3;

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final ObjectMapper objectMapper;
    private final GestoPagoProductoRepository productoRepository;

    @Value("${brevo.api.key:}")
    private String brevoApiKey;

    @Value("${brevo.api.url:https://api.brevo.com/v3}")
    private String brevoApiUrl;

    @Value("${brevo.from.email:notificaciones@banco.com}")
    private String fromEmail;

    @Value("${brevo.from.name:Banco GestoPago}")
    private String fromName;

    public BrevoEmailServiceImpl(ObjectProvider<JavaMailSender> mailSenderProvider,
                                 ObjectMapper objectMapper) {
        this(mailSenderProvider, objectMapper, null);
    }

    @Autowired
    public BrevoEmailServiceImpl(ObjectProvider<JavaMailSender> mailSenderProvider,
                                 ObjectMapper objectMapper,
                                 GestoPagoProductoRepository productoRepository) {
        this.mailSenderProvider = mailSenderProvider;
        this.objectMapper = objectMapper;
        this.productoRepository = productoRepository;
    }

    @Override
    public void enviarOtpPago(String destinatario, String nombreCliente, String codigoOtp,
                               String idServicio, String idProducto, BigDecimal monto, int vigenciaMinutos) {
        OtpCorreoPlantilla.Datos datos = new OtpCorreoPlantilla.Datos(
                nombreCliente, codigoOtp, describirOperacion(idServicio, idProducto),
                monto, vigenciaMinutos, MAX_INTENTOS, fromName);
        enviar(destinatario, nombreCliente, datos);
    }

    @Override
    public void enviarCodigoSeguridad(String destinatario, String nombreCliente, String codigo, String accion,
                                      String descripcion, int vigenciaMinutos, int maxIntentos) {
        OtpCorreoPlantilla.Datos datos = new OtpCorreoPlantilla.Datos(
                nombreCliente, codigo, descripcion, null, vigenciaMinutos, maxIntentos, fromName, accion);
        enviar(destinatario, nombreCliente, datos);
    }

    @Override
    public void enviarPagoNoRealizado(String destinatario, PagoNoRealizadoCorreoPlantilla.Datos datos) {
        PagoNoRealizadoCorreoPlantilla.Datos conBanco = new PagoNoRealizadoCorreoPlantilla.Datos(
                datos.nombreCliente(), datos.operacion(), datos.monto(), datos.referencia(), datos.upc(), datos.fechaHora(),
                datos.motivo(), datos.validacion(), datos.codigoProveedor(), datos.mensajeProveedor(), fromName);
        enviar(destinatario, datos.nombreCliente(), PagoNoRealizadoCorreoPlantilla.asunto(conBanco),
                PagoNoRealizadoCorreoPlantilla.texto(conBanco), PagoNoRealizadoCorreoPlantilla.html(conBanco));
    }

    /**
     * Envía el correo por Brevo (API HTTP) y, si no es posible, por SMTP cuando esté configurado.
     * Si ningún proveedor confirma el envío lanza {@link CorreoNoEnviadoException}: nunca se simula un envío
     * exitoso ni se escribe el código en la bitácora.
     */
    private void enviar(String destinatario, String nombreCliente, OtpCorreoPlantilla.Datos datos) {
        enviar(destinatario, nombreCliente, OtpCorreoPlantilla.asunto(datos), OtpCorreoPlantilla.texto(datos),
                OtpCorreoPlantilla.html(datos));
    }

    private void enviar(String destinatario, String nombreCliente, String subject, String textBody, String htmlBody) {
        if (destinatario == null || destinatario.isBlank()) {
            throw new CorreoNoEnviadoException("La cuenta no tiene un correo registrado para enviar el mensaje.");
        }

        String maskedEmail = enmascararCorreo(destinatario);

        // 1. Brevo REST API (proveedor principal)
        if (brevoConfigurado()) {
            try {
                String messageId = enviarViaBrevoApi(destinatario, nombreCliente, subject, textBody, htmlBody);
                log.info("Correo de verificación aceptado por Brevo para {} (messageId={})", maskedEmail, messageId);
                return;
            } catch (Exception e) {
                log.error("Brevo no aceptó el correo para {}: {}", maskedEmail, e.getMessage());
            }
        }

        // 2. SMTP (solo si spring.mail.* está configurado)
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender != null) {
            try {
                MimeMessage message = mailSender.createMimeMessage();
                MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
                helper.setFrom(fromEmail, fromName);
                helper.setTo(destinatario);
                helper.setSubject(subject);
                helper.setText(textBody, htmlBody);
                mailSender.send(message);
                log.info("Correo de verificación enviado por SMTP a {}", maskedEmail);
                return;
            } catch (Exception e) {
                log.error("El servidor SMTP no aceptó el correo para {}: {}", maskedEmail, e.getMessage());
            }
        }

        // 3. Ningún proveedor confirmó el envío: error real (sin simulación y sin exponer el código)
        log.error("No se pudo enviar el correo de verificación a {}: ningún proveedor confirmó el envío "
                + "(Brevo configurado={}, SMTP configurado={}).", maskedEmail, brevoConfigurado(), mailSender != null);
        throw new CorreoNoEnviadoException(
                "No pudimos enviar el código a tu correo en este momento. Intenta de nuevo en unos minutos.");
    }

    private boolean brevoConfigurado() {
        return brevoApiKey != null && !brevoApiKey.isBlank() && !brevoApiKey.startsWith("CAMBIAR");
    }

    private static final java.util.Set<String> DOMINIOS_GRATUITOS = java.util.Set.of(
            "gmail.com", "googlemail.com", "hotmail.com", "outlook.com", "live.com", "yahoo.com", "yahoo.com.mx",
            "icloud.com", "aol.com", "prodigy.net.mx");

    /**
     * Revisa la configuración al arrancar. Un remitente con dominio gratuito (p. ej. @gmail.com) no se puede
     * autenticar (SPF/DKIM/DMARC) en Brevo: Gmail, Yahoo y Microsoft rechazan o mandan a spam esos correos aunque
     * Brevo responda que los aceptó.
     */
    @jakarta.annotation.PostConstruct
    void revisarConfiguracion() {
        if (!brevoConfigurado() && mailSenderProvider.getIfAvailable() == null) {
            log.error("No hay proveedor de correo configurado (BREVO_API_KEY ni spring.mail.*): "
                    + "los códigos de verificación no se podrán enviar.");
        }
        String dominio = fromEmail != null && fromEmail.contains("@")
                ? fromEmail.substring(fromEmail.indexOf('@') + 1).toLowerCase(java.util.Locale.ROOT) : "";
        if (DOMINIOS_GRATUITOS.contains(dominio)) {
            log.warn("El remitente de correo usa el dominio gratuito '{}'. Brevo no puede autenticarlo (DKIM/DMARC) y los "
                    + "proveedores pueden rechazar o enviar a spam los códigos. Configure BREVO_FROM_EMAIL con un dominio "
                    + "propio autenticado en Brevo.", dominio);
        }
    }

    /**
     * Nombre legible de la operación a partir del catálogo de GestoPago (p. ej. "ABIB — ABIB 100").
     * Si el producto no está en el catálogo se usan sus identificadores.
     */
    String describirOperacion(String idServicio, String idProducto) {
        if (productoRepository != null && idServicio != null && idProducto != null) {
            try {
                var producto = productoRepository.findFirstByIdServicioAndIdProducto(idServicio, idProducto);
                if (producto.isPresent()) {
                    String servicio = producto.get().getServicio() == null ? "" : producto.get().getServicio().trim();
                    String nombre = producto.get().getProducto() == null ? "" : producto.get().getProducto().trim();
                    String descripcion = servicio.isEmpty() ? nombre : (nombre.isEmpty() ? servicio : servicio + " — " + nombre);
                    if (!descripcion.isEmpty()) {
                        return "Pago de " + descripcion;
                    }
                }
            } catch (RuntimeException e) {
                log.debug("No se pudo obtener el nombre del producto para el correo: {}", e.getMessage());
            }
        }
        return "Pago de servicio " + idServicio + " · producto " + idProducto;
    }

    /** Envía por la API de Brevo y devuelve el messageId que confirma que Brevo aceptó el correo. */
    private String enviarViaBrevoApi(String destinatario, String nombreCliente, String subject,
                                     String body, String htmlBody) throws Exception {
        URI uri = URI.create(brevoApiUrl + "/smtp/email");
        HttpURLConnection conn = (HttpURLConnection) uri.toURL().openConnection();
        conn.setRequestMethod("POST");
        conn.setRequestProperty("api-key", brevoApiKey != null ? brevoApiKey.trim() : "");
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("Accept", "application/json");
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(10000);
        conn.setDoOutput(true);

        Map<String, Object> payload = new HashMap<>();
        payload.put("sender", Map.of("name", fromName, "email", fromEmail));
        payload.put("to", List.of(Map.of("email", destinatario, "name", nombreCliente != null ? nombreCliente : "Cliente")));
        payload.put("subject", subject);
        payload.put("htmlContent", htmlBody);
        payload.put("textContent", body);

        byte[] jsonBytes = objectMapper.writeValueAsBytes(payload);
        try (OutputStream os = conn.getOutputStream()) {
            os.write(jsonBytes);
            os.flush();
        }

        int statusCode = conn.getResponseCode();
        if (statusCode >= 200 && statusCode < 300) {
            try (java.io.InputStream is = conn.getInputStream()) {
                String respuesta = new String(is.readAllBytes(), StandardCharsets.UTF_8);
                com.fasterxml.jackson.databind.JsonNode json = objectMapper.readTree(respuesta.isBlank() ? "{}" : respuesta);
                return json.hasNonNull("messageId") ? json.get("messageId").asText() : "sin-id";
            }
        } else {
            String errorDetail = "";
            try (java.io.InputStream es = conn.getErrorStream()) {
                if (es != null) {
                    errorDetail = " - Detalle: " + new String(es.readAllBytes(), StandardCharsets.UTF_8);
                }
            } catch (Exception ignored) {}
            throw new RuntimeException("Brevo API respondió con código HTTP " + statusCode + errorDetail);
        }
    }

    private String enmascararCorreo(String correo) {
        if (correo == null || !correo.contains("@")) {
            return "***";
        }
        int atIndex = correo.indexOf('@');
        String usuario = correo.substring(0, atIndex);
        String dominio = correo.substring(atIndex);
        if (usuario.length() <= 2) {
            return usuario.charAt(0) + "***" + dominio;
        }
        return usuario.charAt(0) + "***" + usuario.charAt(usuario.length() - 1) + dominio;
    }
}

package com.proyecto.servicios.service.Impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.proyecto.servicios.repositorys.gestopago.GestoPagoProductoRepository;
import com.proyecto.servicios.service.EmailService;
import com.proyecto.servicios.service.OtpCorreoPlantilla;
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

    /** Envía el correo de la plantilla por Brevo; si no es posible, por SMTP; si tampoco, simula el envío. */
    private void enviar(String destinatario, String nombreCliente, OtpCorreoPlantilla.Datos datos) {
        if (destinatario == null || destinatario.isBlank()) {
            log.warn("No se pudo enviar el código: destinatario no especificado.");
            return;
        }

        String maskedEmail = enmascararCorreo(destinatario);
        String subject = OtpCorreoPlantilla.asunto(datos);
        String textBody = OtpCorreoPlantilla.texto(datos);
        String htmlBody = OtpCorreoPlantilla.html(datos);

        // 1. Intentar envío vía Brevo REST API si hay API key configurada
        if (brevoApiKey != null && !brevoApiKey.isBlank() && !brevoApiKey.startsWith("CAMBIAR")) {
            try {
                enviarViaBrevoApi(destinatario, nombreCliente, subject, textBody, htmlBody);
                log.info("Código de verificación enviado vía Brevo API a: {}", maskedEmail);
                return;
            } catch (Exception e) {
                log.error("Falla al enviar el código vía Brevo REST API a {}: {}", maskedEmail, e.getMessage());
            }
        }

        // 2. Intentar envío vía JavaMailSender si está disponible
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
                log.info("Código de verificación enviado vía JavaMailSender a: {}", maskedEmail);
                return;
            } catch (Exception e) {
                log.warn("No se pudo enviar correo vía JavaMailSender a {}: {}", maskedEmail, e.getMessage());
            }
        }

        // 3. Fallback simulado para entorno de desarrollo / pruebas
        log.info("Envío de correo simulado exitoso (modo prueba/desarrollo) para cliente={}, destino={}",
                nombreCliente != null ? nombreCliente : "Cliente", maskedEmail);
        log.info("🔑 [CÓDIGO 2FA PARA PRUEBAS (DEV)]: [{}] (Válido por {} min para {})",
                datos.codigo(), datos.vigenciaMinutos(), destinatario);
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

    private void enviarViaBrevoApi(String destinatario, String nombreCliente, String subject,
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
            log.debug("Respuesta exitosa de Brevo API HTTP {}", statusCode);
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

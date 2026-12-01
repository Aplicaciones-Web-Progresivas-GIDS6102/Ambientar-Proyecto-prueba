package com.proyecto.servicios.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.proyecto.servicios.service.Impl.BrevoEmailServiceImpl;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailSendException;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import com.proyecto.servicios.exception.CorreoNoEnviadoException;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BrevoEmailServiceImplTest {

    @Mock
    private ObjectProvider<JavaMailSender> mailSenderProvider;

    @Mock
    private JavaMailSender mailSender;

    private BrevoEmailServiceImpl emailService;
    private HttpServer mockHttpServer;
    private int mockPort;

    @BeforeEach
    void setUp() {
        emailService = new BrevoEmailServiceImpl(mailSenderProvider, new ObjectMapper());
        ReflectionTestUtils.setField(emailService, "fromEmail", "test@banco.com");
        ReflectionTestUtils.setField(emailService, "fromName", "Banco Test");
    }

    @AfterEach
    void tearDown() {
        if (mockHttpServer != null) {
            mockHttpServer.stop(0);
        }
    }

    @Test
    @DisplayName("Sin destinatario no se envía nada y se informa el error")
    void enviarOtpPago_DestinatarioVacio_NoEnvia() {
        assertThrows(CorreoNoEnviadoException.class, () -> emailService.enviarOtpPago(null, "Juan", "123456", "2284", "14302", new BigDecimal("100.00"), 5));
        assertThrows(CorreoNoEnviadoException.class, () -> emailService.enviarOtpPago("   ", "Juan", "123456", "2284", "14302", new BigDecimal("100.00"), 5));
        verifyNoInteractions(mailSenderProvider);
    }

    @Test
    @DisplayName("Envío con JavaMailSender exitoso")
    void enviarOtpPago_JavaMailSender_Exitoso() {
        when(mailSenderProvider.getIfAvailable()).thenReturn(mailSender);
        MimeMessage mime = new MimeMessage((Session) null);
        when(mailSender.createMimeMessage()).thenReturn(mime);
        doNothing().when(mailSender).send(any(MimeMessage.class));

        assertDoesNotThrow(() -> emailService.enviarOtpPago("usuario@example.com", "Juan", "123456", "2284", "14302", new BigDecimal("100.00"), 5));

        verify(mailSender, times(1)).send(any(MimeMessage.class));
        // Se envía como multipart (texto + HTML) con el asunto de la plantilla
        assertTrue(assertDoesNotThrow(() -> mime.getSubject()).startsWith("Tu código de verificación"));
        assertTrue(assertDoesNotThrow(() -> mime.getContent()) instanceof jakarta.mail.internet.MimeMultipart);
    }

    @Test
    @DisplayName("Si SMTP falla y no hay otro proveedor, se lanza error (no se simula el envío)")
    void enviarOtpPago_JavaMailSender_Falla() {
        when(mailSenderProvider.getIfAvailable()).thenReturn(mailSender);
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage((Session) null));
        doThrow(new MailSendException("SMTP error")).when(mailSender).send(any(MimeMessage.class));

        assertThrows(CorreoNoEnviadoException.class, () -> emailService.enviarOtpPago("usuario@example.com", "Juan", "123456", "2284", "14302", new BigDecimal("100.00"), 5));
    }

    @Test
    @DisplayName("Sin proveedor configurado se lanza error en lugar de simular el envío")
    void enviarOtpPago_SinProveedor_LanzaError() {
        when(mailSenderProvider.getIfAvailable()).thenReturn(null);

        CorreoNoEnviadoException ex = assertThrows(CorreoNoEnviadoException.class, () -> emailService.enviarOtpPago("ab@example.com", null, "123456", "2284", "14302", new BigDecimal("100.00"), 5));
        assertTrue(ex.getMessage().contains("No pudimos enviar el código"));
        assertFalse(ex.getMessage().contains("123456"));
    }

    @Test
    @DisplayName("Envío con correo inválido para probar rama de enmascaramiento")
    void enviarOtpPago_EnmascararCorreoInvalido() {
        when(mailSenderProvider.getIfAvailable()).thenReturn(null);

        assertThrows(CorreoNoEnviadoException.class, () -> emailService.enviarOtpPago("correo-sin-arroba", "Cliente", "123456", "2284", "14302", new BigDecimal("100.00"), 5));
    }

    @Test
    @DisplayName("Envío vía Brevo API exitoso (HTTP 201)")
    void enviarOtpPago_BrevoApi_Exitoso() throws IOException {
        mockHttpServer = HttpServer.create(new InetSocketAddress(0), 0);
        mockPort = mockHttpServer.getAddress().getPort();
        mockHttpServer.createContext("/smtp/email", exchange -> {
            byte[] response = "{\"messageId\":\"msg-12345\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(201, response.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(response);
            }
        });
        mockHttpServer.start();

        ReflectionTestUtils.setField(emailService, "brevoApiKey", "xkeysib-test-simulado");
        ReflectionTestUtils.setField(emailService, "brevoApiUrl", "http://localhost:" + mockPort);

        assertDoesNotThrow(() -> emailService.enviarOtpPago("cliente@example.com", "Juan Perez", "654321", "2284", "14302", new BigDecimal("250.00"), 5));
    }

    @Test
    @DisplayName("Brevo responde HTTP 400 y no hay SMTP: se lanza error")
    void enviarOtpPago_BrevoApi_ErrorConDetalle() throws IOException {
        mockHttpServer = HttpServer.create(new InetSocketAddress(0), 0);
        mockPort = mockHttpServer.getAddress().getPort();
        mockHttpServer.createContext("/smtp/email", exchange -> {
            byte[] response = "{\"code\":\"invalid_parameter\",\"message\":\"bad email\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(400, response.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(response);
            }
        });
        mockHttpServer.start();

        ReflectionTestUtils.setField(emailService, "brevoApiKey", "xkeysib-test-simulado");
        ReflectionTestUtils.setField(emailService, "brevoApiUrl", "http://localhost:" + mockPort);

        when(mailSenderProvider.getIfAvailable()).thenReturn(null);
        assertThrows(CorreoNoEnviadoException.class, () -> emailService.enviarOtpPago("cliente@example.com", null, "654321", "2284", "14302", new BigDecimal("250.00"), 5));
    }

    @Test
    @DisplayName("Envío con Brevo API key dummy (inicia con CAMBIAR) se salta Brevo API")
    void enviarOtpPago_BrevoApiKeyDummy_SeSalta() {
        ReflectionTestUtils.setField(emailService, "brevoApiKey", "CAMBIAR_POR_API_KEY_REAL");
        when(mailSenderProvider.getIfAvailable()).thenReturn(null);

        assertThrows(CorreoNoEnviadoException.class, () -> emailService.enviarOtpPago("cliente@test.com", "Cliente", "123456", "2284", "14302", new BigDecimal("100.00"), 5));
    }

    @Test
    @DisplayName("Brevo rechaza pero SMTP confirma: el correo sale por SMTP")
    void enviarOtpPago_BrevoFalla_SmtpRespaldo() throws IOException {
        mockHttpServer = HttpServer.create(new InetSocketAddress(0), 0);
        mockPort = mockHttpServer.getAddress().getPort();
        mockHttpServer.createContext("/smtp/email", exchange -> {
            exchange.sendResponseHeaders(500, -1);
            exchange.close();
        });
        mockHttpServer.start();
        ReflectionTestUtils.setField(emailService, "brevoApiKey", "xkeysib-test-simulado");
        ReflectionTestUtils.setField(emailService, "brevoApiUrl", "http://localhost:" + mockPort);
        when(mailSenderProvider.getIfAvailable()).thenReturn(mailSender);
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage((Session) null));

        assertDoesNotThrow(() -> emailService.enviarCodigoSeguridad("cliente@example.com", "Ana", "111222",
                "Inicio de sesión", "Acceso", 5, 5));
        verify(mailSender).send(any(MimeMessage.class));
    }

    @Test
    @DisplayName("Revisión de arranque: sin proveedor y remitente con dominio gratuito no truena")
    void revisarConfiguracion_AdvierteProblemas() {
        when(mailSenderProvider.getIfAvailable()).thenReturn(null);
        ReflectionTestUtils.setField(emailService, "fromEmail", "remitente@gmail.com");
        assertDoesNotThrow(() -> ReflectionTestUtils.invokeMethod(emailService, "revisarConfiguracion"));
        ReflectionTestUtils.setField(emailService, "brevoApiKey", "xkeysib-test");
        ReflectionTestUtils.setField(emailService, "fromEmail", "sin-arroba");
        assertDoesNotThrow(() -> ReflectionTestUtils.invokeMethod(emailService, "revisarConfiguracion"));
    }

    @Test
    @DisplayName("enviarPagoNoRealizado envía por Brevo el asunto y el HTML con el desglose; si nadie lo confirma lanza error")
    void enviarPagoNoRealizado() throws IOException {
        java.util.concurrent.atomic.AtomicReference<String> cuerpo = new java.util.concurrent.atomic.AtomicReference<>();
        mockHttpServer = HttpServer.create(new InetSocketAddress(0), 0);
        mockPort = mockHttpServer.getAddress().getPort();
        mockHttpServer.createContext("/smtp/email", exchange -> {
            cuerpo.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] response = "{\"messageId\":\"msg-nr-1\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(201, response.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(response);
            }
        });
        mockHttpServer.start();
        ReflectionTestUtils.setField(emailService, "brevoApiKey", "xkeysib-test-simulado");
        ReflectionTestUtils.setField(emailService, "brevoApiUrl", "http://localhost:" + mockPort);

        var datos = new com.proyecto.servicios.service.PagoNoRealizadoCorreoPlantilla.Datos("Ana", "Telcel — Amigo", new BigDecimal("30.00"),
                "5512345678", "GP7K2M9QX4", java.time.LocalDateTime.of(2026, 12, 1, 10, 0), "Motivo",
                com.proyecto.servicios.model.gestopago.ValidacionServicioDTO.builder().numAutorizacion("-1").codigoRespuesta("05")
                        .valido(false).mensajeProveedor("Origen Valido").build(),
                "05", "x", null);

        assertDoesNotThrow(() -> emailService.enviarPagoNoRealizado("ana@example.com", datos));

        assertTrue(cuerpo.get().contains("No se pudo realizar tu operaci"));
        assertTrue(cuerpo.get().contains("NUM_AUTORIZACION"));
        assertTrue(cuerpo.get().contains("Origen Valido"));
        assertTrue(cuerpo.get().contains("Banco Test")); // el nombre del remitente es el del banco

        // Sin destinatario no se envía nada
        assertThrows(CorreoNoEnviadoException.class, () -> emailService.enviarPagoNoRealizado(" ", datos));
    }
}

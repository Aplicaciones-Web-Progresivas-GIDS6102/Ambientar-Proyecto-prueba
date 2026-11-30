package com.proyecto.servicios.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.proyecto.servicios.entity.gestopago.GestoPagoProducto;
import com.proyecto.servicios.repositorys.gestopago.GestoPagoProductoRepository;
import com.proyecto.servicios.service.Impl.BrevoEmailServiceImpl;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class OtpCorreoPlantillaTest {

    private HttpServer servidor;

    @AfterEach
    void cerrar() {
        if (servidor != null) {
            servidor.stop(0);
        }
    }

    private static OtpCorreoPlantilla.Datos datos(String nombre) {
        return new OtpCorreoPlantilla.Datos(nombre, "482913", "Pago de ABIB — ABIB 100",
                new BigDecimal("1250.5"), 5, 3, "Banco GestoPago");
    }

    @Test
    @DisplayName("El HTML incluye el código destacado, la operación, el importe, la vigencia y el aviso de seguridad")
    void htmlConDiseno() {
        String html = OtpCorreoPlantilla.html(datos("Lizeth"));

        assertThat(html).startsWith("<!DOCTYPE html>");
        assertThat(html).contains("Hola, Lizeth");
        assertThat(html).contains(">482913</p>");
        assertThat(html).contains("Pago de ABIB — ABIB 100");
        assertThat(html).contains("$1,250.50 MXN");
        assertThat(html).contains("5 minutos").contains("3 intentos");
        assertThat(html).contains("Nunca compartas este código");
        assertThat(html).contains("Banco GestoPago");
        // Diseño para clientes de correo: tablas y estilos en línea
        assertThat(html).contains("role=\"presentation\"").contains("style=\"");
    }

    @Test
    @DisplayName("Escapa el HTML de los datos del cliente para evitar inyección")
    void escapaHtml() {
        String html = OtpCorreoPlantilla.html(datos("<script>alert('x')</script> & Co"));
        assertThat(html).doesNotContain("<script>");
        assertThat(html).contains("&lt;script&gt;alert(&#39;x&#39;)&lt;/script&gt; &amp; Co");
    }

    @Test
    @DisplayName("Asunto y versión de texto plano para clientes que no muestran HTML")
    void asuntoYTexto() {
        assertThat(OtpCorreoPlantilla.asunto(datos("Lizeth")))
                .isEqualTo("Tu código de verificación para autorizar tu pago - Banco GestoPago");
        String texto = OtpCorreoPlantilla.texto(datos(null));
        assertThat(texto).startsWith("Hola, cliente.");
        assertThat(texto).contains("482913").contains("$1,250.50 MXN").contains("5 minutos");
        assertThat(OtpCorreoPlantilla.html(datos("  "))).contains("Hola, cliente");
        // Sin importe (código de inicio de sesión): no se muestra la fila de importe
        OtpCorreoPlantilla.Datos login = new OtpCorreoPlantilla.Datos("Ana", "123456", "Inicio de sesión en tu cuenta",
                null, 5, 5, "Banco GestoPago", OtpCorreoPlantilla.ACCION_INICIO_SESION);
        assertThat(OtpCorreoPlantilla.texto(login)).doesNotContain("Importe").contains("para iniciar sesión es: 123456");
        assertThat(OtpCorreoPlantilla.html(login)).doesNotContain("Importe").contains("Inicio de sesión en tu cuenta");
        assertThat(OtpCorreoPlantilla.asunto(login)).startsWith("Tu código de verificación para iniciar sesión");
        assertThat(OtpCorreoPlantilla.importe(null)).isEqualTo("No especificado");
    }

    @Test
    @DisplayName("Brevo recibe htmlContent y textContent con el nombre del producto del catálogo")
    @SuppressWarnings("unchecked")
    void brevoRecibeHtml() throws Exception {
        AtomicReference<String> cuerpo = new AtomicReference<>();
        servidor = HttpServer.create(new InetSocketAddress(0), 0);
        servidor.createContext("/smtp/email", exchange -> {
            cuerpo.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] respuesta = "{\"messageId\":\"m-1\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(201, respuesta.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(respuesta);
            }
        });
        servidor.start();

        GestoPagoProductoRepository repo = mock(GestoPagoProductoRepository.class);
        when(repo.findFirstByIdServicioAndIdProducto("2284", "14302"))
                .thenReturn(Optional.of(GestoPagoProducto.builder().servicio("ABIB").producto("ABIB 100").build()));
        BrevoEmailServiceImpl servicio = new BrevoEmailServiceImpl(
                (ObjectProvider<JavaMailSender>) mock(ObjectProvider.class), new ObjectMapper(), repo);
        ReflectionTestUtils.setField(servicio, "brevoApiKey", "xkeysib-prueba");
        ReflectionTestUtils.setField(servicio, "brevoApiUrl", "http://localhost:" + servidor.getAddress().getPort());
        ReflectionTestUtils.setField(servicio, "fromEmail", "notificaciones@banco.com");
        ReflectionTestUtils.setField(servicio, "fromName", "Banco GestoPago");

        servicio.enviarOtpPago("cliente@example.com", "Lizeth", "654321", "2284", "14302", new BigDecimal("100.00"), 5);

        JsonNode json = new ObjectMapper().readTree(cuerpo.get());
        assertThat(json.get("htmlContent").asText()).contains("654321").contains("Pago de ABIB — ABIB 100");
        assertThat(json.get("textContent").asText()).contains("654321");
        assertThat(json.get("subject").asText()).startsWith("Tu código de verificación");
    }

    @Test
    @DisplayName("Si el producto no está en el catálogo se describe con sus identificadores")
    @SuppressWarnings("unchecked")
    void descripcionSinCatalogo() {
        GestoPagoProductoRepository repo = mock(GestoPagoProductoRepository.class);
        when(repo.findFirstByIdServicioAndIdProducto(anyString(), anyString())).thenReturn(Optional.empty());
        BrevoEmailServiceImpl servicio = new BrevoEmailServiceImpl(
                (ObjectProvider<JavaMailSender>) mock(ObjectProvider.class), new ObjectMapper(), repo);
        String descripcion = ReflectionTestUtils.invokeMethod(servicio, "describirOperacion", "9", "8");
        assertThat(descripcion).isEqualTo("Pago de servicio 9 · producto 8");

        when(repo.findFirstByIdServicioAndIdProducto("1", "2")).thenThrow(new RuntimeException("BD caída"));
        assertThat((String) ReflectionTestUtils.invokeMethod(servicio, "describirOperacion", "1", "2"))
                .isEqualTo("Pago de servicio 1 · producto 2");
    }
}

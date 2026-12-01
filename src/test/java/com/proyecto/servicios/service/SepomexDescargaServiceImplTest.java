package com.proyecto.servicios.service;

import com.proyecto.servicios.service.Impl.SepomexDescargaServiceImpl;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SepomexDescargaServiceImplTest {

    private HttpServer servidor;

    @AfterEach
    void detener() {
        if (servidor != null) {
            servidor.stop(0);
        }
    }

    private static final String PAGINA = "<html><form><input type=\"hidden\" name=\"__VIEWSTATE\" value=\"ABC+/=\" />"
            + "<input type=\"hidden\" name=\"__EVENTVALIDATION\" value=\"x&amp;y\" />"
            + "<input type=\"hidden\" name=\"__EVENTTARGET\" id=\"__EVENTTARGET\" value=\"\" /></form></html>";

    private static byte[] zip(String entrada, String contenido) throws IOException {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(salida)) {
            zip.putNextEntry(new ZipEntry(entrada));
            zip.write(contenido.getBytes(StandardCharsets.ISO_8859_1));
            zip.closeEntry();
        }
        return salida.toByteArray();
    }

    private String iniciar(String pagina, int estadoDescarga, String tipo, byte[] descarga, AtomicReference<String> cuerpoRecibido)
            throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/exportar", exchange -> {
            if ("GET".equals(exchange.getRequestMethod())) {
                byte[] html = pagina.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "text/html; charset=utf-8");
                exchange.sendResponseHeaders(200, html.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(html);
                }
                return;
            }
            cuerpoRecibido.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.getResponseHeaders().add("Content-Type", tipo);
            exchange.sendResponseHeaders(estadoDescarga, descarga.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(descarga);
            }
        });
        servidor.start();
        return "http://127.0.0.1:" + servidor.getAddress().getPort() + "/exportar";
    }

    @Test
    @DisplayName("Envía el formulario con los campos ocultos y la opción Todos/TXT, y lee el .txt del zip en ISO-8859-1")
    void descargaElCatalogo() throws Exception {
        AtomicReference<String> recibido = new AtomicReference<>();
        String contenido = "Leyenda\nd_codigo|d_asenta|D_mnpio|d_estado\n44100|Guadalajara Centro|Guadalajara|Jalisco\n01000|San Ángel|Álvaro Obregón|Ciudad de México\n";
        String url = iniciar(PAGINA, 200, "application/octet-stream", zip("CPdescarga.txt", contenido), recibido);

        try (var lector = new SepomexDescargaServiceImpl(url).abrirCatalogoOficial()) {
            assertThat(lector.lines().toList()).contains("01000|San Ángel|Álvaro Obregón|Ciudad de México");
        }
        assertThat(recibido.get())
                .contains("__VIEWSTATE=ABC%2B%2F%3D")
                .contains("__EVENTVALIDATION=x%26y") // &amp; se decodifica antes de reenviar
                .contains("cboEdo=00")
                .contains("rblTipo=txt")
                .contains("btnDescarga.x=10");
    }

    @Test
    @DisplayName("Si la página cambió (sin formulario) o devuelve HTML en lugar del zip, falla con un mensaje claro")
    void fallaSiLaPaginaCambio() throws Exception {
        assertThatThrownBy(() -> new SepomexDescargaServiceImpl(
                iniciar("<html>mantenimiento</html>", 200, "text/html", new byte[0], new AtomicReference<>())).abrirCatalogoOficial())
                .isInstanceOf(IOException.class).hasMessageContaining("cambió");
        servidor.stop(0);

        assertThatThrownBy(() -> new SepomexDescargaServiceImpl(
                iniciar(PAGINA, 200, "text/html; charset=utf-8", "<html>error</html>".getBytes(StandardCharsets.UTF_8),
                        new AtomicReference<>())).abrirCatalogoOficial())
                .isInstanceOf(IOException.class).hasMessageContaining("página en lugar del archivo");
        servidor.stop(0);

        assertThatThrownBy(() -> new SepomexDescargaServiceImpl(
                iniciar(PAGINA, 500, "text/plain", new byte[0], new AtomicReference<>())).abrirCatalogoOficial())
                .isInstanceOf(IOException.class).hasMessageContaining("HTTP 500");
    }

    @Test
    @DisplayName("Un zip sin .txt se rechaza")
    void zipSinCatalogo() throws Exception {
        String url = iniciar(PAGINA, 200, "application/octet-stream", zip("leeme.pdf", "x"), new AtomicReference<>());

        assertThatThrownBy(() -> new SepomexDescargaServiceImpl(url).abrirCatalogoOficial())
                .isInstanceOf(IOException.class).hasMessageContaining("no contiene el catálogo");
    }
}

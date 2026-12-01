package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.service.SepomexDescargaService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Descarga el catálogo desde la página oficial de exportación de Correos de México. La página es un formulario ASP.NET:
 * se leen sus campos ocultos (__VIEWSTATE, __EVENTVALIDATION...) y se envía la solicitud «Todos los estados / TXT»,
 * que responde con un zip que contiene CPdescarga.txt.
 */
@Service
@Slf4j
public class SepomexDescargaServiceImpl implements SepomexDescargaService {

    static final String URL_OFICIAL = "https://www.correosdemexico.gob.mx/SSLServicios/ConsultaCP/CodigoPostal_Exportar.aspx";
    /** Tope de lo que se lee del zip descomprimido (el archivo real pesa ~16 MB). */
    static final long LIMITE_BYTES = 120L * 1024 * 1024;

    private static final Pattern ETIQUETA_OCULTA = Pattern.compile("<input\\b[^>]*\\btype=\"hidden\"[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern ATRIBUTO_NOMBRE = Pattern.compile("\\bname=\"([^\"]*)\"", Pattern.CASE_INSENSITIVE);
    private static final Pattern ATRIBUTO_VALOR = Pattern.compile("\\bvalue=\"([^\"]*)\"", Pattern.CASE_INSENSITIVE);

    private final String url;
    private final Duration tiempoConexion = Duration.ofSeconds(30);
    private final Duration tiempoSolicitud = Duration.ofMinutes(5);

    public SepomexDescargaServiceImpl(@Value("${sepomex.descarga.url:" + URL_OFICIAL + "}") String url) {
        this.url = url;
    }

    @Override
    public BufferedReader abrirCatalogoOficial() throws IOException {
        HttpClient cliente = HttpClient.newBuilder()
                .cookieHandler(new CookieManager())
                .connectTimeout(tiempoConexion)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        try {
            log.info("Descargando el catálogo de códigos postales de Correos de México...");
            HttpResponse<String> pagina = cliente.send(
                    solicitud().GET().build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (pagina.statusCode() != 200) {
                throw new IOException("La página de Correos de México respondió HTTP " + pagina.statusCode() + ".");
            }
            Map<String, String> formulario = camposOcultos(pagina.body());
            if (!formulario.containsKey("__VIEWSTATE")) {
                throw new IOException("La página de Correos de México cambió: no se encontró el formulario de descarga.");
            }
            formulario.put("cboEdo", "00");        // todos los estados
            formulario.put("rblTipo", "txt");      // formato TXT separado por pipes
            formulario.put("btnDescarga.x", "10");
            formulario.put("btnDescarga.y", "10");

            HttpResponse<InputStream> descarga = cliente.send(
                    solicitud()
                            .header("Content-Type", "application/x-www-form-urlencoded")
                            .header("Referer", url)
                            .POST(HttpRequest.BodyPublishers.ofString(codificar(formulario)))
                            .build(),
                    HttpResponse.BodyHandlers.ofInputStream());
            return abrirTxtDelZip(descarga);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Descarga del catálogo interrumpida.", e);
        }
    }

    private HttpRequest.Builder solicitud() {
        return HttpRequest.newBuilder(URI.create(url))
                .timeout(tiempoSolicitud)
                .header("User-Agent", "Mozilla/5.0 (compatible; GestoPago-Catalogos/1.0)");
    }

    private static BufferedReader abrirTxtDelZip(HttpResponse<InputStream> respuesta) throws IOException {
        InputStream cuerpo = respuesta.body();
        try {
            if (respuesta.statusCode() != 200) {
                throw new IOException("La descarga de Correos de México respondió HTTP " + respuesta.statusCode() + ".");
            }
            String tipo = respuesta.headers().firstValue("Content-Type").orElse("").toLowerCase(Locale.ROOT);
            if (tipo.startsWith("text/html")) {
                throw new IOException("Correos de México devolvió una página en lugar del archivo del catálogo.");
            }
            ZipInputStream zip = new ZipInputStream(cuerpo);
            ZipEntry entrada;
            while ((entrada = zip.getNextEntry()) != null) {
                if (!entrada.isDirectory() && entrada.getName().toLowerCase(Locale.ROOT).endsWith(".txt")) {
                    // El contenido solo se lee como flujo; nunca se escribe a disco con el nombre de la entrada.
                    return new BufferedReader(new InputStreamReader(new LimitedInputStream(zip, LIMITE_BYTES), StandardCharsets.ISO_8859_1));
                }
            }
            throw new IOException("El archivo descargado no contiene el catálogo (.txt).");
        } catch (IOException | RuntimeException e) {
            cuerpo.close();
            throw e;
        }
    }

    static Map<String, String> camposOcultos(String html) {
        Map<String, String> campos = new LinkedHashMap<>();
        Matcher etiquetas = ETIQUETA_OCULTA.matcher(html);
        while (etiquetas.find()) {
            String etiqueta = etiquetas.group();
            Matcher nombre = ATRIBUTO_NOMBRE.matcher(etiqueta);
            if (!nombre.find()) {
                continue;
            }
            Matcher valor = ATRIBUTO_VALOR.matcher(etiqueta);
            campos.put(nombre.group(1), valor.find() ? decodificarHtml(valor.group(1)) : "");
        }
        return campos;
    }

    private static String decodificarHtml(String texto) {
        return texto.replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&");
    }

    private static String codificar(Map<String, String> campos) {
        return campos.entrySet().stream()
                .map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8) + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
    }

    /** Corta la lectura si el contenido descomprimido supera el tope (protección ante archivos anómalos). */
    static final class LimitedInputStream extends FilterInputStream {
        private long restante;

        LimitedInputStream(InputStream entrada, long limite) {
            super(entrada);
            this.restante = limite;
        }

        @Override
        public int read() throws IOException {
            int b = super.read();
            if (b >= 0 && --restante < 0) {
                throw new IOException("El archivo del catálogo supera el tamaño esperado.");
            }
            return b;
        }

        @Override
        public int read(byte[] buffer, int desde, int largo) throws IOException {
            int n = super.read(buffer, desde, largo);
            if (n > 0) {
                restante -= n;
                if (restante < 0) {
                    throw new IOException("El archivo del catálogo supera el tamaño esperado.");
                }
            }
            return n;
        }
    }
}

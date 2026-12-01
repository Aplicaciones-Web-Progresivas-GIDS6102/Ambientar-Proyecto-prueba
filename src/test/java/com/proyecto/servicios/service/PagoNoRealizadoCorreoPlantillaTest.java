package com.proyecto.servicios.service;

import com.proyecto.servicios.model.gestopago.ValidacionServicioDTO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class PagoNoRealizadoCorreoPlantillaTest {

    private static final ValidacionServicioDTO VALIDACION = ValidacionServicioDTO.builder()
            .numAutorizacion("-1").codigoRespuesta("05").validacionCompletada(false).valido(false)
            .mensajeProveedor("Origen Valido").idDistribuidor("83").ipOrigen("52.9.155.108").codigoDispositivo("GPS83-TPV-17")
            .build();

    private static PagoNoRealizadoCorreoPlantilla.Datos datos(ValidacionServicioDTO validacion) {
        return new PagoNoRealizadoCorreoPlantilla.Datos("Ana Pérez", "Telcel — Paquetes Amigo", new BigDecimal("30.00"),
                "5512345678", "GP7K2M9QX4", LocalDateTime.of(2026, 12, 1, 10, 15),
                "La API de GestoPago no se pudo consumir: no autorizó el origen de la solicitud (código 05).",
                validacion, "05", "message: Origen Valido", "Banco GestoPago");
    }

    @Test
    @DisplayName("El correo dice que no se pudo realizar, que no hubo cargo y desglosa la respuesta de GestoPago")
    void desglosaLaRespuesta() {
        var d = datos(VALIDACION);
        String html = PagoNoRealizadoCorreoPlantilla.html(d);
        String texto = PagoNoRealizadoCorreoPlantilla.texto(d);

        assertThat(PagoNoRealizadoCorreoPlantilla.asunto(d)).isEqualTo("No se pudo realizar tu operación - Banco GestoPago");
        for (String contenido : new String[]{html, texto}) {
            assertThat(contenido).contains("No se pudo realizar")
                    .contains("ningún cargo ni descuento")
                    .contains("NUM_AUTORIZACION").contains("-1")
                    .contains("CODIGO").contains("05")
                    .contains("validationCompleted").contains("isValid").contains("false")
                    .contains("message").contains("Origen Valido")
                    .contains("idDistribuidor").contains("83")
                    .contains("52.9.155.108").contains("GPS83-TPV-17")
                    .contains("GP7K2M9QX4").contains("$30.00 MXN").contains("5512345678")
                    .contains("API de GestoPago no se pudo consumir");
        }
        assertThat(html).contains("Detalle de la respuesta de GestoPago").contains("01/12/2026 10:15");
        // Nunca se incluye la lista de IP autorizadas
        assertThat(html + texto).doesNotContain("validIPS").doesNotContain("163.192.134.186");
    }

    @Test
    @DisplayName("Sin validación de origen (otro rechazo) muestra el código y el mensaje del proveedor")
    void rechazoSinValidacion() {
        var d = datos(null);

        assertThat(PagoNoRealizadoCorreoPlantilla.texto(d)).contains("Código de GestoPago: 05")
                .contains("Respuesta de GestoPago: message: Origen Valido");
        assertThat(PagoNoRealizadoCorreoPlantilla.detalle(d)).hasSize(2);
    }

    @Test
    @DisplayName("Sin respuesta registrada se indica así en lugar de inventar valores; el texto se escapa")
    void sinDatosYEscape() {
        var d = new PagoNoRealizadoCorreoPlantilla.Datos("<b>Ana</b>", "Telcel", null, null, "GP1", null,
                "motivo <script>", ValidacionServicioDTO.builder().valido(false).build(), null, null, "Banco");

        String html = PagoNoRealizadoCorreoPlantilla.html(d);

        assertThat(html).contains("Sin respuesta registrada").doesNotContain("<script>").doesNotContain("<b>Ana</b>")
                .contains("&lt;script&gt;");
        assertThat(PagoNoRealizadoCorreoPlantilla.detalle(d)).extracting(f -> f[0]).contains("NUM_AUTORIZACION", "CODIGO", "message");
    }
}

package com.proyecto.servicios.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TextoProveedorTest {

    private static final String TEXTO_05 = "{validationCompleted=false, codigoDispositivo=GPS83-TPV-17, IP=187.140.67.84, "
            + "isValid=false, validIPS=(83): , (83) [163.192.134.186],[44.205.98.58], 3.143.40.3, message=Origen Valido, idDistribuidor=83}";

    @Test
    @DisplayName("Del texto real del proveedor solo se conservan message, isValid y validationCompleted")
    void resumeSinDatosInternos() {
        String resumen = TextoProveedor.resumir(TEXTO_05);

        assertThat(resumen).isEqualTo("message: Origen Valido · isValid: false · validationCompleted: false");
        assertThat(resumen).doesNotContain("187.140.67.84").doesNotContain("163.192").doesNotContain("GPS83").doesNotContain("validIPS");
    }

    @Test
    @DisplayName("Texto sin formato de mapa: se enmascaran las direcciones IP y se limita la longitud")
    void enmascaraIps() {
        assertThat(TextoProveedor.resumir("Operacion no valida")).isEqualTo("Operacion no valida");
        assertThat(TextoProveedor.resumir("Origen 189.204.69.35 y [163.192.134.186] no permitidos"))
                .isEqualTo("Origen [IP] y [IP] no permitidos");
        assertThat(TextoProveedor.resumir("x".repeat(500))).hasSize(301).endsWith("…");
    }

    @Test
    @DisplayName("Vacío o nulo: «Sin descripción»; un campo ausente devuelve null")
    void vacios() {
        assertThat(TextoProveedor.resumir(null)).isEqualTo("Sin descripción");
        assertThat(TextoProveedor.resumir("   ")).isEqualTo("Sin descripción");
        assertThat(TextoProveedor.valor("{a=1}", "isValid", "(true|false)")).isNull();
        assertThat(TextoProveedor.valor("{message=}", "message", "([^,}]*)")).isNull();
        assertThat(TextoProveedor.valor("{isValid=true}", "isValid", "(true|false)")).isEqualTo("true");
    }
}

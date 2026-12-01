package com.proyecto.servicios.service;

import com.proyecto.servicios.entity.gestopago.GestoPagoProducto;
import com.proyecto.servicios.exception.ValidacionNegocioException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReferenciaProductoTest {

    private static GestoPagoProducto producto(String tipoReferencia) {
        return GestoPagoProducto.builder().servicio("Telcel").producto("Recarga $30").tipoReferencia(tipoReferencia).build();
    }

    @Test
    @DisplayName("Los productos de tipo «a» o «t» (recargas y planes) requieren teléfono; los demás no")
    void identificaProductosDeTelefono() {
        assertThat(ReferenciaProducto.requiereTelefono(producto("a"))).isTrue();
        assertThat(ReferenciaProducto.requiereTelefono(producto(" T "))).isTrue();
        assertThat(ReferenciaProducto.requiereTelefono(producto("b"))).isFalse();
        assertThat(ReferenciaProducto.requiereTelefono(producto("bc"))).isFalse();
        assertThat(ReferenciaProducto.requiereTelefono(producto(null))).isFalse();
        assertThat(ReferenciaProducto.requiereTelefono(null)).isFalse();
    }

    @Test
    @DisplayName("Un teléfono válido de 10 dígitos se acepta (como teléfono o como referencia)")
    void aceptaTelefonoValido() {
        assertThatCode(() -> ReferenciaProducto.validar(producto("a"), "5512345678", "5512345678")).doesNotThrowAnyException();
        assertThatCode(() -> ReferenciaProducto.validar(producto("a"), null, "5512345678")).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"jaisskaba", "55123456AB", "55 1234 5678", "551-234-5678", "+525512345678"})
    @DisplayName("Letras, espacios y guiones se rechazan en recargas y planes")
    void rechazaLetrasYSimbolos(String valor) {
        assertThatThrownBy(() -> ReferenciaProducto.validar(producto("a"), null, valor))
                .isInstanceOf(ValidacionNegocioException.class)
                .hasMessageContaining("solo admite dígitos");
    }

    @Test
    @DisplayName("Un teléfono con menos o más de 10 dígitos se rechaza indicando cuántos se capturaron")
    void rechazaLongitudIncorrecta() {
        assertThatThrownBy(() -> ReferenciaProducto.validar(producto("a"), "55123", null))
                .hasMessageContaining("exactamente 10 dígitos").hasMessageContaining("capturaste 5");
        assertThatThrownBy(() -> ReferenciaProducto.validar(producto("t"), "551234567890", null))
                .hasMessageContaining("capturaste 12");
        assertThatThrownBy(() -> ReferenciaProducto.validar(producto("a"), null, null))
                .hasMessageContaining("Captura el número telefónico");
    }

    @Test
    @DisplayName("Si se envían teléfono y referencia deben ser el mismo número")
    void referenciaDistintaDelTelefono() {
        assertThatThrownBy(() -> ReferenciaProducto.validar(producto("a"), "5512345678", "5599999999"))
                .hasMessageContaining("mismo número telefónico");
    }

    @Test
    @DisplayName("Los productos de referencia (servicios, tags) no cambian: siguen aceptando alfanuméricos")
    void productosDeReferenciaNoCambian() {
        assertThatCode(() -> ReferenciaProducto.validar(producto("b"), null, "REF-987654abc")).doesNotThrowAnyException();
        assertThatCode(() -> ReferenciaProducto.validar(producto(null), null, "ABC")).doesNotThrowAnyException();
    }
}

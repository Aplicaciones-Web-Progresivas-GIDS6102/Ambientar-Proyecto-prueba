package com.proyecto.servicios.security;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PoliticaContrasenaTest {

    @ParameterizedTest
    @ValueSource(strings = {"Mx#9vLq2Tz", "Tr0ub4dor&3xK9", "Río-Verde_47k", "Cafe$Luna81", "k7#Pq!mZ2w"})
    @DisplayName("Contraseñas robustas se aceptan")
    void aceptaFuertes(String password) {
        assertThat(PoliticaContrasena.incumplimientos(password)).isEmpty();
        assertThat(PoliticaContrasena.esValida(password)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Password123!", "P@ssw0rd123", "Qwerty123$", "Contraseña1!", "Abc12345!", "Admin2024#",
            "Aaaaaaa1!", "Asdfgh123!", "Abcdef123$", "12345678Aa!", "Mexico2024!", "Bienvenido1*"})
    @DisplayName("Contraseñas comunes o predecibles se rechazan aunque cumplan longitud y tipos de carácter")
    void rechazaComunes(String password) {
        assertThat(PoliticaContrasena.incumplimientos(password)).contains(PoliticaContrasena.REQ_COMUN);
    }

    @Test
    @DisplayName("Cada requisito faltante se informa")
    void informaCadaRequisito() {
        assertThat(PoliticaContrasena.incumplimientos("ab1!")).contains(PoliticaContrasena.REQ_LONGITUD, PoliticaContrasena.REQ_MAYUSCULA);
        assertThat(PoliticaContrasena.incumplimientos("MX#9VLQ2TZ")).contains(PoliticaContrasena.REQ_MINUSCULA);
        assertThat(PoliticaContrasena.incumplimientos("Mx#vLq!Tzk")).contains(PoliticaContrasena.REQ_NUMERO);
        assertThat(PoliticaContrasena.incumplimientos("Mx9vLq2Tzk")).contains(PoliticaContrasena.REQ_ESPECIAL);
        assertThat(PoliticaContrasena.incumplimientos(" Mx#9vLq2Tz")).contains(PoliticaContrasena.REQ_ESPACIOS);
        assertThat(PoliticaContrasena.incumplimientos("Mx#9vLq2Tz ")).contains(PoliticaContrasena.REQ_ESPACIOS);
        assertThat(PoliticaContrasena.incumplimientos("Mx#9vLq2Tz".repeat(11))).contains(PoliticaContrasena.REQ_LONGITUD_MAXIMA);
        assertThat(PoliticaContrasena.incumplimientos(null)).contains(PoliticaContrasena.REQ_LONGITUD);
        assertThat(PoliticaContrasena.mensaje(List.of("A.", "B."))).endsWith("A. B.");
    }

    @Test
    @DisplayName("No puede contener el usuario ni la parte local del correo")
    void rechazaDatosPersonales() {
        List<String> datos = List.of("lizeth.r", "lizeth.prueba@example.com");
        assertThat(PoliticaContrasena.incumplimientos("Lizeth.R#2025x", datos)).contains(PoliticaContrasena.REQ_DATOS_PERSONALES);
        assertThat(PoliticaContrasena.incumplimientos("x9#LizethPrueba", datos)).contains(PoliticaContrasena.REQ_DATOS_PERSONALES);
        assertThat(PoliticaContrasena.incumplimientos("Mx#9vLq2Tz", datos)).isEmpty();
        assertThat(PoliticaContrasena.incumplimientos("Mx#9vLq2Tz", null)).isEmpty();
    }

    @Test
    @DisplayName("Entrada maliciosa larga se evalúa en tiempo acotado")
    void entradaLargaRapida() {
        long inicio = System.nanoTime();
        PoliticaContrasena.incumplimientos("0123456789".repeat(9) + "x");
        assertThat(System.nanoTime() - inicio).isLessThan(2_000_000_000L);
    }

    @Test
    @DisplayName("La anotación @ContrasenaSegura devuelve un mensaje con los requisitos faltantes")
    void anotacion() {
        record Dto(@ContrasenaSegura String password) {
        }
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        assertThat(validator.validate(new Dto("Mx#9vLq2Tz"))).isEmpty();
        assertThat(validator.validate(new Dto(null))).isEmpty();
        assertThat(validator.validate(new Dto("Password123!")))
                .singleElement().satisfies(v -> assertThat(v.getMessage()).contains("común o fácil de adivinar"));
    }
}

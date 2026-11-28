package com.proyecto.servicios.service.Impl;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;

class TotpServiceImplTest {

    /** Secreto de los vectores de prueba de RFC 6238 (SHA1): "12345678901234567890". */
    private static final byte[] CLAVE_RFC = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);
    private static final String SECRETO_RFC = TotpServiceImpl.base32Encode(CLAVE_RFC);

    private static TotpServiceImpl enInstante(long epochSegundos) {
        return new TotpServiceImpl(Clock.fixed(Instant.ofEpochSecond(epochSegundos), ZoneOffset.UTC));
    }

    @Test
    @DisplayName("Coincide con los vectores de prueba de RFC 6238 (últimos 6 dígitos)")
    void vectoresRfc6238() {
        TotpServiceImpl totp = enInstante(0);
        assertEquals("287082", totp.generarCodigo(CLAVE_RFC, 59 / 30));
        assertEquals("081804", totp.generarCodigo(CLAVE_RFC, 1111111109L / 30));
        assertEquals("050471", totp.generarCodigo(CLAVE_RFC, 1111111111L / 30));
        assertEquals("005924", totp.generarCodigo(CLAVE_RFC, 1234567890L / 30));
    }

    @Test
    @DisplayName("Base32: codifica y decodifica sin pérdida")
    void base32IdaYVuelta() {
        assertEquals("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ", SECRETO_RFC);
        assertArrayEquals(CLAVE_RFC, TotpServiceImpl.base32Decode(SECRETO_RFC));
    }

    @Test
    @DisplayName("Acepta el código actual y el del intervalo anterior/siguiente")
    void verificaConVentana() {
        TotpServiceImpl totp = enInstante(1111111109L);
        long paso = 1111111109L / 30;
        assertEquals(paso, totp.verificarCodigo(SECRETO_RFC, "081804", null));
        assertEquals(paso - 1, totp.verificarCodigo(SECRETO_RFC, totp.generarCodigo(CLAVE_RFC, paso - 1), null));
        assertEquals(paso + 1, totp.verificarCodigo(SECRETO_RFC, totp.generarCodigo(CLAVE_RFC, paso + 1), null));
        assertEquals(-1, totp.verificarCodigo(SECRETO_RFC, totp.generarCodigo(CLAVE_RFC, paso + 2), null));
    }

    @Test
    @DisplayName("Rechaza reutilizar un código ya aceptado")
    void rechazaReutilizacion() {
        TotpServiceImpl totp = enInstante(1111111109L);
        long paso = totp.verificarCodigo(SECRETO_RFC, "081804", null);
        assertTrue(paso > 0);
        assertEquals(-1, totp.verificarCodigo(SECRETO_RFC, "081804", paso));
    }

    @Test
    @DisplayName("Rechaza códigos con formato inválido o sin secreto")
    void rechazaFormatoInvalido() {
        TotpServiceImpl totp = enInstante(1111111109L);
        assertEquals(-1, totp.verificarCodigo(SECRETO_RFC, "12345", null));
        assertEquals(-1, totp.verificarCodigo(SECRETO_RFC, "abcdef", null));
        assertEquals(-1, totp.verificarCodigo(null, "081804", null));
    }

    @Test
    @DisplayName("Genera secretos Base32 de 32 caracteres distintos entre sí")
    void generaSecretos() {
        TotpServiceImpl totp = new TotpServiceImpl();
        String a = totp.generarSecreto();
        String b = totp.generarSecreto();
        assertEquals(32, a.length());
        assertTrue(a.matches("^[A-Z2-7]+$"));
        assertNotEquals(a, b);
    }

    @Test
    @DisplayName("URI otpauth y QR PNG válidos")
    void uriYQr() {
        TotpServiceImpl totp = new TotpServiceImpl();
        String uri = totp.construirUriOtpauth("juan@example.com", SECRETO_RFC);
        assertTrue(uri.startsWith("otpauth://totp/Banco%20GestoPago%3Ajuan%40example.com?secret=" + SECRETO_RFC));
        assertTrue(uri.contains("&issuer=Banco%20GestoPago"));

        byte[] png = totp.generarQrPng(uri);
        assertTrue(png.length > 100);
        assertEquals((byte) 0x89, png[0]);
        assertEquals('P', png[1]);
        assertEquals('N', png[2]);
        assertEquals('G', png[3]);
    }
}

package com.proyecto.servicios.service;

/**
 * Operaciones criptográficas de Google Authenticator (TOTP, RFC 6238):
 * generación de secretos, URI otpauth, código QR y verificación de códigos de 6 dígitos.
 */
public interface TotpService {

    /** Genera un secreto aleatorio de 160 bits codificado en Base32. */
    String generarSecreto();

    /** Construye la URI {@code otpauth://totp/...} que Google Authenticator interpreta al escanear el QR. */
    String construirUriOtpauth(String cuenta, String secretoBase32);

    /** Genera la imagen PNG del código QR para la URI indicada. */
    byte[] generarQrPng(String contenido);

    /**
     * Verifica un código de 6 dígitos contra el secreto, aceptando ±1 intervalo de 30 s.
     *
     * @param ultimoPasoUsado último intervalo ya aceptado (o null); códigos de ese intervalo o anteriores se rechazan.
     * @return el intervalo aceptado, o -1 si el código no es válido.
     */
    long verificarCodigo(String secretoBase32, String codigo, Long ultimoPasoUsado);
}

package com.proyecto.servicios.exception;

/**
 * El usuario tiene Google Authenticator activo y el login no incluyó el código de 6 dígitos.
 */
public class TotpRequeridoException extends RuntimeException {
    public TotpRequeridoException(String message) {
        super(message);
    }
}

package com.proyecto.servicios.exception;

/**
 * El proveedor de correo no confirmó el envío del mensaje. Nunca se debe responder como si se hubiera enviado.
 */
public class CorreoNoEnviadoException extends RuntimeException {
    public CorreoNoEnviadoException(String message) {
        super(message);
    }
}

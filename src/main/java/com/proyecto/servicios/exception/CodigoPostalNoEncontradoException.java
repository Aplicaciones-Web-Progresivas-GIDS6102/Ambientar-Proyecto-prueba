package com.proyecto.servicios.exception;

/**
 * El código postal no existe en el catálogo SEPOMEX cargado.
 */
public class CodigoPostalNoEncontradoException extends RuntimeException {
    public CodigoPostalNoEncontradoException(String message) {
        super(message);
    }
}

package com.proyecto.servicios.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.proyecto.servicios.model.GenericResponse;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

import java.io.IOException;

/**
 * Escribe las respuestas de error de la capa de seguridad (filtro JWT y punto de entrada)
 * con el mismo formato estándar {@link GenericResponse} que usa GlobalExceptionHandler.
 */
public final class ErrorResponseWriter {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private ErrorResponseWriter() {
    }

    public static void escribir(HttpServletResponse response, HttpStatus status, String mensaje) throws IOException {
        GenericResponse cuerpo = GenericResponse.builder()
                .codigo(status.value())
                .mensaje(mensaje)
                .build();
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(MAPPER.writeValueAsString(cuerpo));
    }
}

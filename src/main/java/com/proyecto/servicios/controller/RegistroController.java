package com.proyecto.servicios.controller;

import com.proyecto.servicios.dto.CorreoDisponibilidadRequestDTO;
import com.proyecto.servicios.dto.CorreoDisponibilidadResponseDTO;
import com.proyecto.servicios.dto.RegistroClienteRequestDTO;
import com.proyecto.servicios.dto.RegistroClienteResponseDTO;
import com.proyecto.servicios.model.GenericResponse;
import com.proyecto.servicios.service.RegistroClienteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Registro integral de clientes en un solo envío (sustituye el flujo de dos pasos clienteId + /auth/register).
 */
@RestController
@RequestMapping("/api/v1/registro")
@RequiredArgsConstructor
@Tag(name = "Registro Integral", description = "Alta de cliente, domicilio, información laboral, cuenta, saldo y usuario en una transacción")
public class RegistroController {

    private final RegistroClienteService registroClienteService;

    @Operation(summary = "Registrar cliente y usuario",
            description = "Crea en una sola transacción cliente + domicilio + información laboral + cuenta + saldo inicial + usuario (BCrypt). 409 si CURP, RFC, correo o usuario ya existen.")
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<GenericResponse> registrar(@Valid @RequestBody RegistroClienteRequestDTO request) {
        RegistroClienteResponseDTO resultado = registroClienteService.registrar(request);
        GenericResponse body = GenericResponse.builder()
                .codigo(0)
                .mensaje(resultado.getMensaje())
                .data(resultado)
                .build();
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }

    @Operation(summary = "Disponibilidad del correo",
            description = "Indica si el correo se puede usar para un registro nuevo. Solo devuelve disponible: true/false; "
                    + "nunca datos del cliente existente. El alta vuelve a validarlo (409 si ya existe).")
    @PostMapping(value = "/correo/disponibilidad", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<GenericResponse> correoDisponible(@Valid @RequestBody CorreoDisponibilidadRequestDTO request) {
        boolean disponible = registroClienteService.correoDisponible(request.getCorreo());
        return ResponseEntity.ok(GenericResponse.builder()
                .codigo(0)
                .mensaje(disponible ? "El correo está disponible." : "Este correo ya está registrado. Usa otro correo o inicia sesión.")
                .data(CorreoDisponibilidadResponseDTO.builder().disponible(disponible).build())
                .build());
    }
}

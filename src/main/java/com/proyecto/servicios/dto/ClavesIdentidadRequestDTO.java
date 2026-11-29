package com.proyecto.servicios.dto;

import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * Datos de origen para calcular CURP y RFC. Usa las mismas reglas de formato que {@link ClienteRequestDTO}.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClavesIdentidadRequestDTO {

    @NotBlank(message = "El nombre es obligatorio.")
    @Size(min = 3, max = 62, message = "El nombre debe contener entre 3 y 62 caracteres.")
    @Pattern(regexp = ClienteRequestDTO.PATRON_NOMBRE, message = "El nombre solo debe contener letras separadas por un espacio.")
    private String nombre;

    @Size(max = 62, message = "El segundo nombre no puede exceder 62 caracteres.")
    @Pattern(regexp = "^(?:$|(?=.{3,62}$)[A-Za-zÁÉÍÓÚÜÑáéíóúüñ]+( [A-Za-zÁÉÍÓÚÜÑáéíóúüñ]+)*)$",
            message = "El segundo nombre solo debe contener letras y espacios simples, con entre 3 y 62 caracteres si se proporciona.")
    private String segundoNombre;

    @NotBlank(message = "El apellido paterno es obligatorio.")
    @Size(min = 3, max = 62, message = "El apellido paterno debe contener entre 3 y 62 caracteres.")
    @Pattern(regexp = ClienteRequestDTO.PATRON_NOMBRE, message = "El apellido paterno solo debe contener letras separadas por un espacio.")
    private String apellidoPaterno;

    @NotBlank(message = "El apellido materno es obligatorio.")
    @Size(min = 3, max = 62, message = "El apellido materno debe contener entre 3 y 62 caracteres.")
    @Pattern(regexp = ClienteRequestDTO.PATRON_NOMBRE, message = "El apellido materno solo debe contener letras separadas por un espacio.")
    private String apellidoMaterno;

    @NotNull(message = "La fecha de nacimiento es obligatoria (AAAA-MM-DD).")
    @Past(message = "La fecha de nacimiento debe ser una fecha pasada.")
    @com.fasterxml.jackson.databind.annotation.JsonDeserialize(using = com.proyecto.servicios.config.FlexibleLocalDateDeserializer.class)
    private LocalDate fechaNacimiento;

    @NotBlank(message = "El sexo es obligatorio.")
    @Pattern(regexp = "^(M|F|X)$", message = "El sexo es inválido. Debe ser M, F o X.")
    private String sexo;

    @NotBlank(message = "La entidad de nacimiento es obligatoria.")
    @Pattern(regexp = "^(AS|BC|BS|CC|CL|CM|CS|CH|DF|DG|GT|GR|HG|JC|MC|MN|MS|NT|NL|OC|PL|QT|QR|SP|SL|SR|TC|TS|TL|VZ|YN|ZS|NE)$",
            message = "La entidad de nacimiento no es válida.")
    private String entidadNacimiento;
}

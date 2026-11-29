package com.proyecto.servicios.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * DTO para la solicitud de registro / alta de Cliente en Onboarding con validaciones Bean Validation.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClienteRequestDTO {

    /** Letras (incluye acentos, ñ y ü) separadas por un solo espacio, sin espacios al inicio ni al final. */
    public static final String PATRON_NOMBRE = "^[A-Za-zÁÉÍÓÚÜÑáéíóúüñ]+( [A-Za-zÁÉÍÓÚÜÑáéíóúüñ]+)*$";
    private static final String MENSAJE_FORMATO_NOMBRE =
            " solo debe contener letras separadas por un espacio, sin espacios al inicio, al final ni dobles.";

    @NotBlank(message = "El nombre es obligatorio.")
    @Size(min = 3, max = 62, message = "El nombre debe contener entre 3 y 62 caracteres.")
    @Pattern(regexp = PATRON_NOMBRE, message = "El nombre" + MENSAJE_FORMATO_NOMBRE)
    private String nombre;

    @Size(max = 62, message = "El segundo nombre no puede exceder 62 caracteres.")
    @Pattern(regexp = "^(?:$|(?=.{3,62}$)[A-Za-zÁÉÍÓÚÜÑáéíóúüñ]+( [A-Za-zÁÉÍÓÚÜÑáéíóúüñ]+)*)$",
            message = "El segundo nombre solo debe contener letras y espacios simples, con entre 3 y 62 caracteres si se proporciona.")
    private String segundoNombre;

    @NotBlank(message = "El apellido paterno es obligatorio.")
    @Size(min = 3, max = 62, message = "El apellido paterno debe contener entre 3 y 62 caracteres.")
    @Pattern(regexp = PATRON_NOMBRE, message = "El apellido paterno" + MENSAJE_FORMATO_NOMBRE)
    private String apellidoPaterno;

    @NotBlank(message = "El apellido materno es obligatorio.")
    @Size(min = 3, max = 62, message = "El apellido materno debe contener entre 3 y 62 caracteres.")
    @Pattern(regexp = PATRON_NOMBRE, message = "El apellido materno" + MENSAJE_FORMATO_NOMBRE)
    private String apellidoMaterno;

    @NotNull(message = "La fecha de nacimiento es obligatoria y debe ser una fecha válida (AAAA-MM-DD).")
    @Past(message = "La fecha de nacimiento debe ser una fecha pasada.")
    @com.fasterxml.jackson.databind.annotation.JsonDeserialize(using = com.proyecto.servicios.config.FlexibleLocalDateDeserializer.class)
    private LocalDate fechaNacimiento;

    @NotBlank(message = "La CURP es obligatoria.")
    @Size(min = 18, max = 18, message = "La CURP debe contener exactamente 18 caracteres.")
    @Pattern(regexp = "^[A-Z]{4}\\d{6}[HMX][A-Z]{5}[A-Z0-9]\\d$", message = "El formato de la CURP es inválido.")
    private String curp;

    @NotBlank(message = "El RFC es obligatorio.")
    @Pattern(
            regexp = "^(?:$|[A-ZÑ&]{3}\\d{6}[A-Z0-9]{3}|[A-ZÑ&]{4}\\d{6}[A-Z0-9]{3})$",
            message = "El RFC debe incluir homoclave: 12 caracteres para persona moral o 13 para persona física."
    )
    private String rfc;

    @NotBlank(message = "El sexo es obligatorio.")
    @Pattern(regexp = "^(?i)(M|F|X|HOMBRE|MUJER|MASCULINO|FEMENINO|H)$", message = "El sexo es inválido. Debe ser M, F o X.")
    private String sexo;

    /** Clave RENAPO de la entidad de nacimiento (AS, BC, ..., ZS, NE). Obligatoria en el registro integral. */
    @Pattern(regexp = "^(?:$|AS|BC|BS|CC|CL|CM|CS|CH|DF|DG|GT|GR|HG|JC|MC|MN|MS|NT|NL|OC|PL|QT|QR|SP|SL|SR|TC|TS|TL|VZ|YN|ZS|NE)$",
            message = "La entidad de nacimiento no es válida.")
    private String entidadNacimiento;

    private Long nacionalidadId;

    @Builder.Default
    private String nacionalidad = "MEXICANA";

    private Long estadoCivilId;
    private String estadoCivil;

    @NotBlank(message = "El correo electrónico es obligatorio.")
    @Email(message = "El correo electrónico debe ser una dirección válida.")
    @Pattern(regexp = "^(?:$|[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,})$",
            message = "El correo electrónico debe tener el formato usuario@dominio.ext.")
    @Size(max = 100, message = "El correo electrónico no puede exceder 100 caracteres.")
    private String correo;

    @Pattern(regexp = "^$|^[0-9]{10}$", message = "El móvil debe contener exactamente 10 dígitos numéricos.")
    private String movil;

    @Pattern(regexp = "^$|^[0-9]{10}$", message = "El teléfono móvil debe contener exactamente 10 dígitos numéricos.")
    private String telefonoMovil;

    @Pattern(regexp = "^$|^[0-9]{10,15}$", message = "El teléfono alternativo solo debe contener números (entre 10 y 15 dígitos).")
    private String telefonoAlternativo;

    // Campos de información laboral (flat o nested)
    private String ocupacion;
    private String empresa;
    private BigDecimal ingresoMensual;

    @Valid
    private InformacionLaboralDTO informacionLaboral;

    @NotNull(message = "Los datos del domicilio son obligatorios.")
    @Valid
    private DomicilioDTO domicilio;

    public String getTelefonoMovilFinal() {
        if (telefonoMovil != null && !telefonoMovil.isBlank()) return telefonoMovil;
        return movil;
    }
}

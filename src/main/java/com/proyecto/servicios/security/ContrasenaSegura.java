package com.proyecto.servicios.security;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Valida la contraseña con {@link PoliticaContrasena}; el mensaje lista los requisitos que faltan. */
@Documented
@Constraint(validatedBy = ContrasenaSeguraValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
public @interface ContrasenaSegura {
    String message() default "La contraseña no cumple la política de seguridad.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}

package com.proyecto.servicios.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Respuesta del inicio de sesión.
 * <ul>
 *   <li>estado = AUTENTICADO: se validaron ambos factores; {@code token} es el JWT de acceso.</li>
 *   <li>estado = SEGUNDO_FACTOR_REQUERIDO: la contraseña es correcta pero falta el segundo factor; no hay token de
 *   acceso, solo {@code tokenPendiente} para completar /auth/2fa/verificar.</li>
 *   <li>estado = CONFIGURACION_2FA_REQUERIDA: el usuario no tiene ningún segundo factor; debe configurarlo con
 *   /auth/2fa/* antes de acceder.</li>
 * </ul>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AuthResponseDTO {

    public static final String AUTENTICADO = "AUTENTICADO";
    public static final String SEGUNDO_FACTOR_REQUERIDO = "SEGUNDO_FACTOR_REQUERIDO";
    public static final String CONFIGURACION_2FA_REQUERIDA = "CONFIGURACION_2FA_REQUERIDA";

    private String estado;

    /** JWT de acceso. Solo existe cuando estado = AUTENTICADO. */
    private String token;
    private String tokenType;
    private String username;
    private Long clienteId;
    private Long expiresInSeconds;

    /** Token temporal (sin acceso a la API) para completar el segundo factor. */
    private String tokenPendiente;
    private Long tokenPendienteExpiraEnSegundos;
    /** Métodos disponibles: TOTP y/o EMAIL. */
    private List<String> metodos;
    private String metodoSugerido;
    /** Correo enmascarado al que se envió (o se enviará) el código. */
    private String correoEnmascarado;
    /**
     * Solo cuando el inicio de sesión envía el código por correo: {@code true} si el proveedor confirmó el envío,
     * {@code false} si falló (el cliente debe mostrar el error y ofrecer «Reenviar código»).
     */
    private Boolean correoEnviado;
    private String mensaje;
}

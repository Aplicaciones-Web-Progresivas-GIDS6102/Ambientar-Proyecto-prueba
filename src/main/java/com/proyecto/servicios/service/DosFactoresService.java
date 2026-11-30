package com.proyecto.servicios.service;

import com.proyecto.servicios.dto.AuthResponseDTO;
import com.proyecto.servicios.dto.DosFactoresRequestDTO;
import com.proyecto.servicios.dto.TotpConfiguracionResponseDTO;
import com.proyecto.servicios.entity.Usuario;

import java.util.Map;

/**
 * Segundo factor obligatorio del inicio de sesión. Mecanismos: Google Authenticator (TOTP) y código por correo.
 * Todo usuario debe tener al menos uno activo; quien no tenga ninguno debe configurarlo antes de su primer acceso.
 */
public interface DosFactoresService {

    String METODO_TOTP = "TOTP";
    String METODO_EMAIL = "EMAIL";
    String ETAPA_VERIFICACION = "VERIFICACION";
    String ETAPA_CONFIGURACION = "CONFIGURACION";

    /** Se llama tras validar la contraseña: nunca emite el token de acceso, devuelve el estado pendiente. */
    AuthResponseDTO iniciar(Usuario usuario);

    /** Envía (o reenvía) el código por correo para el token pendiente. */
    AuthResponseDTO enviarCodigoCorreo(String tokenPendiente);

    /** Valida el segundo factor (etapa VERIFICACION) y, si es correcto, emite el token de acceso. */
    AuthResponseDTO verificar(DosFactoresRequestDTO request);

    /** Genera el QR de Google Authenticator para un usuario que aún no tiene segundo factor (etapa CONFIGURACION). */
    TotpConfiguracionResponseDTO configurarTotp(String tokenPendiente);

    /** Activa el primer segundo factor (etapa CONFIGURACION) y, si es correcto, emite el token de acceso. */
    AuthResponseDTO activar(DosFactoresRequestDTO request);

    // ───────── Gestión con sesión iniciada ─────────

    Map<String, Boolean> estado(String username);

    String enviarCodigoGestion(String username);

    void activarCorreo(String username, String codigo);

    void desactivarCorreo(String username, String codigo);
}

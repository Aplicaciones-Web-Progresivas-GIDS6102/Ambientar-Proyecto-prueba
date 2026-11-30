package com.proyecto.servicios.service;

import com.proyecto.servicios.dto.TotpConfiguracionResponseDTO;
import com.proyecto.servicios.entity.Usuario;

/**
 * Vinculación de Google Authenticator con la cuenta del usuario y validación de códigos en el login.
 */
public interface TotpUsuarioService {

    /** Genera un secreto nuevo (pendiente de confirmar) y devuelve el QR para escanearlo. */
    TotpConfiguracionResponseDTO configurar(String username);

    /** PNG del QR del secreto pendiente de confirmar. */
    byte[] obtenerQrPendiente(String username);

    /** Confirma la vinculación con un código válido y activa el TOTP en el login. */
    void activar(String username, String codigo);

    /** Desactiva el TOTP; exige un código válido de la app. */
    void desactivar(String username, String codigo);

    boolean estaHabilitado(String username);

    /**
     * Valida el código de un usuario con TOTP activo y registra el intervalo usado
     * para que no pueda reutilizarse. No guarda el usuario: lo hace quien llama.
     */
    boolean validarCodigoLogin(Usuario usuario, String codigo);

    /**
     * Confirma la vinculación pendiente con un código de la app y marca TOTP como activo en la entidad
     * (el llamador la guarda). Devuelve false si no hay vinculación pendiente o el código no es válido.
     */
    boolean confirmarVinculacion(Usuario usuario, String codigo);
}

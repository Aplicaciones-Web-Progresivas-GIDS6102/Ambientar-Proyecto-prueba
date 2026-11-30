package com.proyecto.servicios.service;

import com.proyecto.servicios.dto.AuthResponseDTO;
import com.proyecto.servicios.entity.Usuario;

/**
 * Único punto que emite el JWT de acceso y crea la sesión. Solo debe invocarse cuando el usuario ya validó
 * su contraseña y su segundo factor.
 */
public interface SesionAccesoService {

    AuthResponseDTO emitir(Usuario usuario);
}

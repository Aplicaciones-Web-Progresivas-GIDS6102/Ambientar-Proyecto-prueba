package com.proyecto.servicios.service;

import com.proyecto.servicios.dto.AuthResponseDTO;
import com.proyecto.servicios.dto.LoginRequestDTO;
import com.proyecto.servicios.dto.RegisterRequestDTO;
import com.proyecto.servicios.dto.UsuarioResponseDTO;

public interface AuthService {

    AuthResponseDTO login(LoginRequestDTO request);

    UsuarioResponseDTO register(RegisterRequestDTO request);

    /**
     * Crea las credenciales (contraseña con BCrypt) de un cliente ya persistido en la transacción actual.
     * Valida que el username no exista y que el cliente no tenga usuario.
     */
    UsuarioResponseDTO crearUsuarioParaCliente(com.proyecto.servicios.entity.Cliente cliente, String username, String password);
}

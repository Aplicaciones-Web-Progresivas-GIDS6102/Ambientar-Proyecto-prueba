package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.dto.AuthResponseDTO;
import com.proyecto.servicios.entity.Sesion;
import com.proyecto.servicios.entity.Usuario;
import com.proyecto.servicios.repositorys.SesionRepository;
import com.proyecto.servicios.repositorys.UsuarioRepository;
import com.proyecto.servicios.security.JwtUtil;
import com.proyecto.servicios.service.SesionAccesoService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class SesionAccesoServiceImpl implements SesionAccesoService {

    private static final long DURACION_TOKEN_SEGUNDOS = 86400L;

    private final UsuarioRepository usuarioRepository;
    private final SesionRepository sesionRepository;
    private final JwtUtil jwtUtil;

    @Override
    @Transactional
    public AuthResponseDTO emitir(Usuario usuario) {
        // Los intentos fallidos se restablecen solo cuando se validaron AMBOS factores.
        usuario.setIntentosFallidos(0);
        usuario.setFechaUltimoAcceso(LocalDateTime.now());
        usuarioRepository.save(usuario);

        // Un nuevo acceso cierra las sesiones activas previas del mismo usuario.
        List<Sesion> previas = sesionRepository.findByUsuarioId(usuario.getId());
        if (previas != null && !previas.isEmpty()) {
            for (Sesion s : previas) {
                if (Boolean.TRUE.equals(s.getActiva())) {
                    s.setActiva(false);
                }
            }
            sesionRepository.saveAll(previas);
        }

        Long clienteId = usuario.getCliente() != null ? usuario.getCliente().getId() : null;
        String token = jwtUtil.generateToken(usuario.getUsername(), clienteId);
        LocalDateTime ahora = LocalDateTime.now();
        sesionRepository.save(Sesion.builder()
                .usuario(usuario)
                .tokenSesion(token)
                .activa(true)
                .fechaInicio(ahora)
                .fechaUltimaActividad(ahora)
                .fechaExpiracion(ahora.plusSeconds(DURACION_TOKEN_SEGUNDOS))
                .build());

        log.info("Inicio de sesión completo (contraseña + segundo factor) para usuario: {}", usuario.getUsername());
        return AuthResponseDTO.builder()
                .estado(AuthResponseDTO.AUTENTICADO)
                .token(token)
                .tokenType("Bearer")
                .username(usuario.getUsername())
                .clienteId(clienteId)
                .expiresInSeconds(DURACION_TOKEN_SEGUNDOS)
                .build();
    }
}

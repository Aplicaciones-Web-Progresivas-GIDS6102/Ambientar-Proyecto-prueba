package com.proyecto.servicios.service;

import com.proyecto.servicios.dto.AuthResponseDTO;
import com.proyecto.servicios.entity.Cliente;
import com.proyecto.servicios.entity.Sesion;
import com.proyecto.servicios.entity.Usuario;
import com.proyecto.servicios.repositorys.SesionRepository;
import com.proyecto.servicios.repositorys.UsuarioRepository;
import com.proyecto.servicios.security.JwtUtil;
import com.proyecto.servicios.service.Impl.SesionAccesoServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SesionAccesoServiceImplTest {

    @Test
    @DisplayName("Emite el token de acceso, registra la sesión, cierra las previas y restablece los intentos")
    void emite() {
        UsuarioRepository usuarios = mock(UsuarioRepository.class);
        SesionRepository sesiones = mock(SesionRepository.class);
        JwtUtil jwt = mock(JwtUtil.class);
        SesionAccesoServiceImpl servicio = new SesionAccesoServiceImpl(usuarios, sesiones, jwt);

        Usuario usuario = Usuario.builder().id(10L).username("lizeth").intentosFallidos(3)
                .cliente(Cliente.builder().id(1L).build()).build();
        Sesion previa = Sesion.builder().id(1L).activa(true).build();
        when(sesiones.findByUsuarioId(10L)).thenReturn(List.of(previa));
        when(jwt.generateToken("lizeth", 1L)).thenReturn("jwt.acceso");

        AuthResponseDTO r = servicio.emitir(usuario);

        assertThat(r.getEstado()).isEqualTo(AuthResponseDTO.AUTENTICADO);
        assertThat(r.getToken()).isEqualTo("jwt.acceso");
        assertThat(r.getTokenType()).isEqualTo("Bearer");
        assertThat(r.getClienteId()).isEqualTo(1L);
        assertThat(usuario.getIntentosFallidos()).isZero();
        assertThat(usuario.getFechaUltimoAcceso()).isNotNull();
        assertThat(previa.getActiva()).isFalse();
        verify(sesiones).save(argThat((Sesion s) -> "jwt.acceso".equals(s.getTokenSesion()) && s.getActiva()));
        verify(sesiones).saveAll(any());
    }
}

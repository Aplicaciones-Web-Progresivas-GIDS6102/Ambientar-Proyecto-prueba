package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.dto.TotpConfiguracionResponseDTO;
import com.proyecto.servicios.entity.Cliente;
import com.proyecto.servicios.entity.Usuario;
import com.proyecto.servicios.exception.SegundoFactorInvalidoException;
import com.proyecto.servicios.exception.ValidacionNegocioException;
import com.proyecto.servicios.repositorys.UsuarioRepository;
import com.proyecto.servicios.service.AesCipherService;
import com.proyecto.servicios.service.TotpService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TotpUsuarioServiceImplTest {

    @Mock
    private UsuarioRepository usuarioRepository;
    @Mock
    private TotpService totpService;
    @Mock
    private AesCipherService aesCipherService;

    @InjectMocks
    private TotpUsuarioServiceImpl servicio;

    private Usuario usuario;

    @BeforeEach
    void setUp() {
        usuario = Usuario.builder()
                .id(1L)
                .username("juanperez")
                .cliente(Cliente.builder().id(1L).correo("juan@example.com").build())
                .totpHabilitado(false)
                .build();
        lenient().when(usuarioRepository.findByUsername("juanperez")).thenReturn(Optional.of(usuario));
        lenient().when(aesCipherService.cifrar(anyString())).thenAnswer(i -> "enc:" + i.getArgument(0));
        lenient().when(aesCipherService.descifrar(anyString())).thenAnswer(i -> ((String) i.getArgument(0)).substring(4));
    }

    @Test
    @DisplayName("Configurar guarda el secreto cifrado y devuelve QR + clave manual")
    void configurar() {
        when(totpService.generarSecreto()).thenReturn("SECRETO");
        when(totpService.construirUriOtpauth("juan@example.com", "SECRETO")).thenReturn("otpauth://totp/x");
        when(totpService.generarQrPng("otpauth://totp/x")).thenReturn(new byte[]{1, 2, 3});

        TotpConfiguracionResponseDTO dto = servicio.configurar("juanperez");

        assertEquals("SECRETO", dto.getSecreto());
        assertEquals("otpauth://totp/x", dto.getOtpauthUri());
        assertEquals("data:image/png;base64,AQID", dto.getQrBase64());
        assertFalse(dto.isHabilitado());
        assertEquals("enc:SECRETO", usuario.getTotpSecret());
        assertFalse(usuario.getTotpHabilitado());
        verify(usuarioRepository).save(usuario);
    }

    @Test
    @DisplayName("Configurar falla si ya está activo")
    void configurarYaActivo() {
        usuario.setTotpHabilitado(true);
        assertThrows(ValidacionNegocioException.class, () -> servicio.configurar("juanperez"));
        verify(totpService, never()).generarSecreto();
    }

    @Test
    @DisplayName("Activar con código válido habilita TOTP y registra el intervalo")
    void activarValido() {
        usuario.setTotpSecret("enc:SECRETO");
        when(totpService.verificarCodigo("SECRETO", "123456", null)).thenReturn(42L);

        servicio.activar("juanperez", "123456");

        assertTrue(usuario.getTotpHabilitado());
        assertEquals(42L, usuario.getTotpUltimoPaso());
    }

    @Test
    @DisplayName("Activar con código inválido no habilita TOTP")
    void activarInvalido() {
        usuario.setTotpSecret("enc:SECRETO");
        when(totpService.verificarCodigo("SECRETO", "000000", null)).thenReturn(-1L);

        assertThrows(SegundoFactorInvalidoException.class, () -> servicio.activar("juanperez", "000000"));
        assertFalse(usuario.getTotpHabilitado());
    }

    @Test
    @DisplayName("Activar sin configurar antes falla")
    void activarSinConfigurar() {
        assertThrows(ValidacionNegocioException.class, () -> servicio.activar("juanperez", "123456"));
    }

    @Test
    @DisplayName("Desactivar con código válido borra el secreto")
    void desactivar() {
        usuario.setTotpHabilitado(true);
        usuario.setCorreo2faHabilitado(true);
        usuario.setTotpSecret("enc:SECRETO");
        when(totpService.verificarCodigo("SECRETO", "123456", null)).thenReturn(42L);

        servicio.desactivar("juanperez", "123456");

        assertFalse(usuario.getTotpHabilitado());
        assertNull(usuario.getTotpSecret());
        assertNull(usuario.getTotpUltimoPaso());
    }

    @Test
    @DisplayName("No permite desactivar TOTP si es el único segundo factor del usuario")
    void desactivarUnicoMetodo() {
        usuario.setTotpHabilitado(true);
        usuario.setTotpSecret("enc:SECRETO");

        ValidacionNegocioException ex = assertThrows(ValidacionNegocioException.class,
                () -> servicio.desactivar("juanperez", "123456"));
        assertTrue(ex.getMessage().contains("al menos un método"));
        assertTrue(usuario.getTotpHabilitado());
    }

    @Test
    @DisplayName("Confirmar la vinculación pendiente activa TOTP solo con un código válido")
    void confirmarVinculacion() {
        usuario.setTotpSecret("enc:SECRETO");
        when(totpService.verificarCodigo("SECRETO", "000000", null)).thenReturn(-1L);
        assertFalse(servicio.confirmarVinculacion(usuario, "000000"));
        assertFalse(usuario.getTotpHabilitado());

        when(totpService.verificarCodigo("SECRETO", "123456", null)).thenReturn(7L);
        assertTrue(servicio.confirmarVinculacion(usuario, "123456"));
        assertTrue(usuario.getTotpHabilitado());
        assertFalse(servicio.confirmarVinculacion(usuario, "123456"));
    }

    @Test
    @DisplayName("QR pendiente no se entrega cuando TOTP ya está activo")
    void qrPendienteYaActivo() {
        usuario.setTotpHabilitado(true);
        usuario.setTotpSecret("enc:SECRETO");
        assertThrows(ValidacionNegocioException.class, () -> servicio.obtenerQrPendiente("juanperez"));
    }

    @Test
    @DisplayName("validarCodigoLogin solo acepta si TOTP está activo")
    void validarCodigoLogin() {
        usuario.setTotpSecret("enc:SECRETO");
        assertFalse(servicio.validarCodigoLogin(usuario, "123456"));

        usuario.setTotpHabilitado(true);
        when(totpService.verificarCodigo("SECRETO", "123456", null)).thenReturn(7L);
        assertTrue(servicio.validarCodigoLogin(usuario, "123456"));
        assertEquals(7L, usuario.getTotpUltimoPaso());
    }
}

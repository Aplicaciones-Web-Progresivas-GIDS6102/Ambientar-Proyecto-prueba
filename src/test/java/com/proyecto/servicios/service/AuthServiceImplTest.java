package com.proyecto.servicios.service;

import com.proyecto.servicios.dto.AuthResponseDTO;
import com.proyecto.servicios.dto.LoginRequestDTO;
import com.proyecto.servicios.dto.RegisterRequestDTO;
import com.proyecto.servicios.dto.UsuarioResponseDTO;
import com.proyecto.servicios.entity.Cliente;
import com.proyecto.servicios.entity.Usuario;
import com.proyecto.servicios.exception.ClienteNoEncontradoException;
import com.proyecto.servicios.exception.CredencialesInvalidasException;
import com.proyecto.servicios.exception.UsuarioYaExisteException;
import com.proyecto.servicios.exception.ValidacionNegocioException;
import com.proyecto.servicios.repositorys.ClienteRepository;
import com.proyecto.servicios.repositorys.UsuarioRepository;
import com.proyecto.servicios.service.Impl.AuthServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private ClienteRepository clienteRepository;

    @Mock
    private DosFactoresService dosFactoresService;

    @Mock
    private SesionAccesoService sesionAccesoService;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private TotpUsuarioService totpUsuarioService;

    @InjectMocks
    private AuthServiceImpl authService;

    private Cliente clienteMock;
    private Usuario usuarioMock;

    @BeforeEach
    void setUp() {
        clienteMock = Cliente.builder()
                .id(1L)
                .nombre("Juan")
                .apellidoPaterno("Perez")
                .correo("juan.perez@example.com")
                .activo(true)
                .build();

        usuarioMock = Usuario.builder()
                .id(10L)
                .cliente(clienteMock)
                .username("juanperez")
                .passwordHash("encodedPassword123")
                .activo(true)
                .bloqueado(false)
                .intentosFallidos(0)
                .build();
    }

    @Test
    @DisplayName("Contraseña correcta sin segundo factor: NO entrega token de acceso, delega en el 2FA")
    void login_ContrasenaCorrecta_NoEmiteToken() {
        LoginRequestDTO request = LoginRequestDTO.builder()
                .correo("juan.perez@example.com")
                .password("password123")
                .build();
        AuthResponseDTO pendiente = AuthResponseDTO.builder()
                .estado(AuthResponseDTO.CONFIGURACION_2FA_REQUERIDA).tokenPendiente("pre.2fa").build();

        when(usuarioRepository.findByClienteCorreoIgnoreCase("juan.perez@example.com")).thenReturn(Optional.of(usuarioMock));
        when(passwordEncoder.matches("password123", "encodedPassword123")).thenReturn(true);
        when(dosFactoresService.iniciar(usuarioMock)).thenReturn(pendiente);

        AuthResponseDTO response = authService.login(request);

        assertSame(pendiente, response);
        assertNull(response.getToken());
        verifyNoInteractions(sesionAccesoService);
    }

    @Test
    @DisplayName("Login Falla: Contraseña incorrecta incrementa intentos fallidos")
    void login_Falla_ContrasenaIncorrecta() {
        LoginRequestDTO request = LoginRequestDTO.builder()
                .correo("juan.perez@example.com")
                .password("wrongpassword")
                .build();

        when(usuarioRepository.findByClienteCorreoIgnoreCase("juan.perez@example.com")).thenReturn(Optional.of(usuarioMock));
        when(passwordEncoder.matches("wrongpassword", "encodedPassword123")).thenReturn(false);

        assertThrows(CredencialesInvalidasException.class, () -> authService.login(request));

        assertEquals(1, usuarioMock.getIntentosFallidos());
        verify(usuarioRepository, times(1)).save(usuarioMock);
    }

    @Test
    @DisplayName("Login Falla: Quinto intento fallido bloquea el usuario")
    void login_Falla_QuintoIntentoBloquea() {
        usuarioMock.setIntentosFallidos(4);
        LoginRequestDTO request = LoginRequestDTO.builder()
                .correo("juan.perez@example.com")
                .password("wrongpassword")
                .build();

        when(usuarioRepository.findByClienteCorreoIgnoreCase("juan.perez@example.com")).thenReturn(Optional.of(usuarioMock));
        when(passwordEncoder.matches("wrongpassword", "encodedPassword123")).thenReturn(false);

        assertThrows(CredencialesInvalidasException.class, () -> authService.login(request));

        assertEquals(5, usuarioMock.getIntentosFallidos());
        assertTrue(usuarioMock.getBloqueado());
        verify(usuarioRepository, times(1)).save(usuarioMock);
    }

    @Test
    @DisplayName("Login Falla: Usuario o contraseña no existen")
    void login_Falla_UsuarioNoExiste() {
        LoginRequestDTO request = LoginRequestDTO.builder()
                .correo("inexistente@example.com")
                .password("password123")
                .build();

        when(usuarioRepository.findByClienteCorreoIgnoreCase("inexistente@example.com")).thenReturn(Optional.empty());

        assertThrows(CredencialesInvalidasException.class, () -> authService.login(request));
    }

    @Test
    @DisplayName("Login Falla: Usuario bloqueado o inactivo")
    void login_Falla_UsuarioBloqueado() {
        usuarioMock.setBloqueado(true);
        LoginRequestDTO request = LoginRequestDTO.builder()
                .correo("juan.perez@example.com")
                .password("password123")
                .build();

        when(usuarioRepository.findByClienteCorreoIgnoreCase("juan.perez@example.com")).thenReturn(Optional.of(usuarioMock));
        when(passwordEncoder.matches("password123", "encodedPassword123")).thenReturn(true);

        assertThrows(ValidacionNegocioException.class, () -> authService.login(request));
    }

    @Test
    @DisplayName("Login Falla: Cliente inactivo o nulo")
    void login_Falla_ClienteInactivo() {
        clienteMock.setActivo(false);
        LoginRequestDTO request = LoginRequestDTO.builder()
                .correo("juan.perez@example.com")
                .password("password123")
                .build();

        when(usuarioRepository.findByClienteCorreoIgnoreCase("juan.perez@example.com")).thenReturn(Optional.of(usuarioMock));
        when(passwordEncoder.matches("password123", "encodedPassword123")).thenReturn(true);

        assertThrows(ValidacionNegocioException.class, () -> authService.login(request));
    }

    @Test
    @DisplayName("Registro Exitoso: Crea nuevo usuario para cliente existente")
    void register_Exitoso() {
        RegisterRequestDTO request = RegisterRequestDTO.builder()
                .clienteId(1L)
                .username("nuevousuario")
                .password("Mx#9vLq2Tz")
                .build();

        when(usuarioRepository.existsByUsername("nuevousuario")).thenReturn(false);
        when(clienteRepository.findById(1L)).thenReturn(Optional.of(clienteMock));
        when(usuarioRepository.findByClienteId(1L)).thenReturn(Optional.empty());
        when(passwordEncoder.encode("Mx#9vLq2Tz")).thenReturn("encodedPassword");
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(i -> {
            Usuario u = i.getArgument(0);
            u.setId(20L);
            u.setFechaCreacion(LocalDateTime.now());
            return u;
        });

        UsuarioResponseDTO response = authService.register(request);

        assertNotNull(response);
        assertEquals(20L, response.getId());
        assertEquals("nuevousuario", response.getUsername());
        assertEquals(1L, response.getClienteId());
    }

    @Test
    @DisplayName("Registro Falla: el backend rechaza una contraseña débil o que contiene el usuario y no la guarda")
    void register_Falla_ContrasenaDebil() {
        when(usuarioRepository.existsByUsername("nuevousuario")).thenReturn(false);
        when(clienteRepository.findById(1L)).thenReturn(Optional.of(clienteMock));
        when(usuarioRepository.findByClienteId(1L)).thenReturn(Optional.empty());

        for (String debil : new String[]{"pass123", "Password123!", "Nuevousuario#7"}) {
            RegisterRequestDTO request = RegisterRequestDTO.builder()
                    .clienteId(1L).username("nuevousuario").password(debil).build();
            ValidacionNegocioException ex = assertThrows(ValidacionNegocioException.class, () -> authService.register(request));
            assertTrue(ex.getMessage().startsWith("La contraseña no cumple la política de seguridad"));
        }
        verify(passwordEncoder, never()).encode(anyString());
        verify(usuarioRepository, never()).save(any(Usuario.class));
    }

    @Test
    @DisplayName("Registro Falla: Nombre de usuario ya existe")
    void register_Falla_UsernameExiste() {
        RegisterRequestDTO request = RegisterRequestDTO.builder()
                .clienteId(1L)
                .username("juanperez")
                .password("pass123")
                .build();

        when(usuarioRepository.existsByUsername("juanperez")).thenReturn(true);

        assertThrows(UsuarioYaExisteException.class, () -> authService.register(request));
    }

    @Test
    @DisplayName("Registro Falla: Cliente no existe")
    void register_Falla_ClienteNoExiste() {
        RegisterRequestDTO request = RegisterRequestDTO.builder()
                .clienteId(99L)
                .username("nuevousuario")
                .password("pass123")
                .build();

        when(usuarioRepository.existsByUsername("nuevousuario")).thenReturn(false);
        when(clienteRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ClienteNoEncontradoException.class, () -> authService.register(request));
    }

    @Test
    @DisplayName("Registro Falla: Cliente ya posee un usuario registrado")
    void register_Falla_ClienteYaTieneUsuario() {
        RegisterRequestDTO request = RegisterRequestDTO.builder()
                .clienteId(1L)
                .username("nuevousuario")
                .password("pass123")
                .build();

        when(usuarioRepository.existsByUsername("nuevousuario")).thenReturn(false);
        when(clienteRepository.findById(1L)).thenReturn(Optional.of(clienteMock));
        when(usuarioRepository.findByClienteId(1L)).thenReturn(Optional.of(usuarioMock));

        assertThrows(ValidacionNegocioException.class, () -> authService.register(request));
    }

    @Test
    @DisplayName("Login con TOTP activo y sin código: queda pendiente del segundo factor, sin token")
    void login_TotpActivo_SinCodigo_Pendiente() {
        usuarioMock.setTotpHabilitado(true);
        LoginRequestDTO request = LoginRequestDTO.builder()
                .correo("juan.perez@example.com").password("password123").build();
        when(usuarioRepository.findByClienteCorreoIgnoreCase("juan.perez@example.com")).thenReturn(Optional.of(usuarioMock));
        when(passwordEncoder.matches("password123", "encodedPassword123")).thenReturn(true);
        when(dosFactoresService.iniciar(usuarioMock)).thenReturn(AuthResponseDTO.builder()
                .estado(AuthResponseDTO.SEGUNDO_FACTOR_REQUERIDO).tokenPendiente("pre.2fa").build());

        AuthResponseDTO response = authService.login(request);

        assertEquals(AuthResponseDTO.SEGUNDO_FACTOR_REQUERIDO, response.getEstado());
        assertNull(response.getToken());
        verifyNoInteractions(sesionAccesoService);
        assertEquals(0, usuarioMock.getIntentosFallidos());
    }

    @Test
    @DisplayName("Login con TOTP activo y código inválido: suma intento fallido")
    void login_TotpActivo_CodigoInvalido() {
        usuarioMock.setTotpHabilitado(true);
        LoginRequestDTO request = LoginRequestDTO.builder()
                .correo("juan.perez@example.com").password("password123").codigoTotp("000000").build();
        when(usuarioRepository.findByClienteCorreoIgnoreCase("juan.perez@example.com")).thenReturn(Optional.of(usuarioMock));
        when(passwordEncoder.matches("password123", "encodedPassword123")).thenReturn(true);
        when(totpUsuarioService.validarCodigoLogin(usuarioMock, "000000")).thenReturn(false);

        assertThrows(CredencialesInvalidasException.class, () -> authService.login(request));
        assertEquals(1, usuarioMock.getIntentosFallidos());
        verifyNoInteractions(sesionAccesoService);
    }

    @Test
    @DisplayName("Login con TOTP activo y código válido: emite token")
    void login_TotpActivo_CodigoValido() {
        usuarioMock.setTotpHabilitado(true);
        LoginRequestDTO request = LoginRequestDTO.builder()
                .correo("juan.perez@example.com").password("password123").codigoTotp("123456").build();
        when(usuarioRepository.findByClienteCorreoIgnoreCase("juan.perez@example.com")).thenReturn(Optional.of(usuarioMock));
        when(passwordEncoder.matches("password123", "encodedPassword123")).thenReturn(true);
        when(totpUsuarioService.validarCodigoLogin(usuarioMock, "123456")).thenReturn(true);
        when(sesionAccesoService.emitir(usuarioMock)).thenReturn(AuthResponseDTO.builder()
                .estado(AuthResponseDTO.AUTENTICADO).token("mock.jwt.token").build());

        AuthResponseDTO response = authService.login(request);

        assertEquals("mock.jwt.token", response.getToken());
        verifyNoInteractions(dosFactoresService);
    }

    @Test
    @DisplayName("Login sin TOTP con codigoTotp enviado: lo ignora y exige el segundo factor configurado")
    void login_SinTotp_IgnoraCodigoYQuedaPendiente() {
        LoginRequestDTO request = LoginRequestDTO.builder()
                .correo("juan.perez@example.com").password("password123").codigoTotp("123456").build();
        when(usuarioRepository.findByClienteCorreoIgnoreCase("juan.perez@example.com")).thenReturn(Optional.of(usuarioMock));
        when(passwordEncoder.matches("password123", "encodedPassword123")).thenReturn(true);
        when(dosFactoresService.iniciar(usuarioMock)).thenReturn(AuthResponseDTO.builder()
                .estado(AuthResponseDTO.SEGUNDO_FACTOR_REQUERIDO).build());

        assertNull(authService.login(request).getToken());
        verifyNoInteractions(totpUsuarioService, sesionAccesoService);
    }
}

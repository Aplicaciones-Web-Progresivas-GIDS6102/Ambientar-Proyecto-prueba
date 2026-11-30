package com.proyecto.servicios.service;

import com.proyecto.servicios.dto.AuthResponseDTO;
import com.proyecto.servicios.dto.DosFactoresRequestDTO;
import com.proyecto.servicios.dto.TotpConfiguracionResponseDTO;
import com.proyecto.servicios.entity.Cliente;
import com.proyecto.servicios.entity.CodigoDosFactores;
import com.proyecto.servicios.entity.CodigoDosFactores.Proposito;
import com.proyecto.servicios.entity.Usuario;
import com.proyecto.servicios.exception.CorreoNoEnviadoException;
import com.proyecto.servicios.exception.CredencialesInvalidasException;
import com.proyecto.servicios.exception.SegundoFactorInvalidoException;
import com.proyecto.servicios.exception.ValidacionNegocioException;
import com.proyecto.servicios.repositorys.CodigoDosFactoresRepository;
import com.proyecto.servicios.repositorys.UsuarioRepository;
import com.proyecto.servicios.security.JwtUtil;
import com.proyecto.servicios.service.Impl.DosFactoresServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Escenarios obligatorios del 2FA a nivel de servicio:
 * 1) TOTP activo, 2) solo correo, 3) sin método → configuración, 4) código incorrecto, 5) código expirado,
 * 8) ambos factores correctos → token de acceso. (6 y 7 se prueban en JwtAuthenticationFilterTest.)
 */
class DosFactoresServiceImplTest {

    private UsuarioRepository usuarioRepository;
    private TotpUsuarioService totpUsuarioService;
    private SesionAccesoService sesionAccesoService;
    private EmailService emailService;
    private JwtUtil jwtUtil;
    private DosFactoresServiceImpl servicio;

    private final List<CodigoDosFactores> codigos = new ArrayList<>();
    private final AtomicLong secuencia = new AtomicLong(1);
    private Usuario usuario;

    private static final AuthResponseDTO ACCESO = AuthResponseDTO.builder()
            .estado(AuthResponseDTO.AUTENTICADO).token("jwt.de.acceso").build();

    @BeforeEach
    void setUp() {
        usuarioRepository = mock(UsuarioRepository.class);
        totpUsuarioService = mock(TotpUsuarioService.class);
        sesionAccesoService = mock(SesionAccesoService.class);
        emailService = mock(EmailService.class);
        CodigoDosFactoresRepository codigoRepository = repositorioEnMemoria();

        jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret", "clave-de-pruebas-para-firmar-tokens-jwt-hmac-sha256!!");
        ReflectionTestUtils.setField(jwtUtil, "expirationMs", 86400000L);

        servicio = new DosFactoresServiceImpl(usuarioRepository, codigoRepository, totpUsuarioService,
                sesionAccesoService, emailService, new BCryptPasswordEncoder(4), jwtUtil);

        Cliente cliente = Cliente.builder().id(1L).nombre("Lizeth").correo("lizeth.prueba@example.com").activo(true).build();
        usuario = Usuario.builder().id(10L).cliente(cliente).username("lizeth").activo(true).bloqueado(false)
                .intentosFallidos(0).build();
        when(usuarioRepository.findByUsername("lizeth")).thenReturn(Optional.of(usuario));
        when(sesionAccesoService.emitir(usuario)).thenReturn(ACCESO);
    }

    private CodigoDosFactoresRepository repositorioEnMemoria() {
        CodigoDosFactoresRepository repo = mock(CodigoDosFactoresRepository.class);
        when(repo.save(any())).thenAnswer(inv -> {
            CodigoDosFactores c = inv.getArgument(0);
            if (c.getId() == null) {
                c.setId(secuencia.getAndIncrement());
                codigos.add(c);
            }
            return c;
        });
        when(repo.findFirstByUsuarioIdAndPropositoAndConsumidoFalseOrderByFechaCreacionDesc(anyLong(), any()))
                .thenAnswer(inv -> codigos.stream()
                        .filter(c -> c.getUsuarioId().equals(inv.getArgument(0)) && c.getProposito() == inv.getArgument(1)
                                && !c.getConsumido())
                        .max(Comparator.comparing(CodigoDosFactores::getId)));
        when(repo.findAllByUsuarioIdAndPropositoAndConsumidoFalse(anyLong(), any()))
                .thenAnswer(inv -> codigos.stream()
                        .filter(c -> c.getUsuarioId().equals(inv.getArgument(0)) && c.getProposito() == inv.getArgument(1)
                                && !c.getConsumido())
                        .toList());
        when(repo.countByUsuarioIdAndFechaCreacionAfter(anyLong(), any()))
                .thenAnswer(inv -> codigos.stream()
                        .filter(c -> c.getUsuarioId().equals(inv.getArgument(0))
                                && c.getFechaCreacion().isAfter(inv.getArgument(1)))
                        .count());
        doAnswer(inv -> codigos.remove((CodigoDosFactores) inv.getArgument(0))).when(repo).delete(any());
        when(repo.findFirstByUsuarioIdOrderByFechaCreacionDesc(anyLong()))
                .thenAnswer(inv -> codigos.stream()
                        .filter(c -> c.getUsuarioId().equals(inv.getArgument(0)))
                        .max(Comparator.comparing(CodigoDosFactores::getId)));
        return repo;
    }

    /** Código enviado en el último correo. */
    private String ultimoCodigoEnviado() {
        ArgumentCaptor<String> codigo = ArgumentCaptor.forClass(String.class);
        verify(emailService, atLeastOnce()).enviarCodigoSeguridad(anyString(), any(), codigo.capture(), anyString(),
                anyString(), anyInt(), anyInt());
        return codigo.getValue();
    }

    /** Simula que ya pasaron 31 s desde el último código (para poder reenviar). */
    private void envejecerCodigos() {
        codigos.forEach(c -> c.setFechaCreacion(c.getFechaCreacion().minusSeconds(31)));
    }

    private DosFactoresRequestDTO req(String token, String metodo, String codigo) {
        return DosFactoresRequestDTO.builder().tokenPendiente(token).metodo(metodo).codigo(codigo).build();
    }

    // ───────── Escenario 1: TOTP activo ─────────

    @Test
    @DisplayName("1) Con Google Authenticator activo: pide el código TOTP y no entrega token de acceso")
    void totpActivoPideCodigo() {
        usuario.setTotpHabilitado(true);

        AuthResponseDTO r = servicio.iniciar(usuario);

        assertThat(r.getEstado()).isEqualTo(AuthResponseDTO.SEGUNDO_FACTOR_REQUERIDO);
        assertThat(r.getToken()).isNull();
        assertThat(r.getTokenPendiente()).isNotBlank();
        assertThat(r.getMetodos()).containsExactly("TOTP");
        assertThat(r.getMetodoSugerido()).isEqualTo("TOTP");
        assertThat(jwtUtil.esTokenDeAcceso(r.getTokenPendiente())).isFalse();
        verifyNoInteractions(emailService, sesionAccesoService);
    }

    @Test
    @DisplayName("8) TOTP correcto validado en el servidor: entrega el token de acceso")
    void totpCorrectoDaAcceso() {
        usuario.setTotpHabilitado(true);
        String pendiente = servicio.iniciar(usuario).getTokenPendiente();
        when(totpUsuarioService.validarCodigoLogin(usuario, "123456")).thenReturn(true);

        AuthResponseDTO r = servicio.verificar(req(pendiente, "TOTP", "123456"));

        assertThat(r.getToken()).isEqualTo("jwt.de.acceso");
        verify(sesionAccesoService).emitir(usuario);
    }

    @Test
    @DisplayName("4) TOTP incorrecto: rechaza, suma intento fallido y al 5.º bloquea la cuenta")
    void totpIncorrectoBloquea() {
        usuario.setTotpHabilitado(true);
        String pendiente = servicio.iniciar(usuario).getTokenPendiente();
        when(totpUsuarioService.validarCodigoLogin(eq(usuario), anyString())).thenReturn(false);

        for (int i = 1; i <= 4; i++) {
            assertThatThrownBy(() -> servicio.verificar(req(pendiente, "TOTP", "000000")))
                    .isInstanceOf(SegundoFactorInvalidoException.class);
        }
        assertThat(usuario.getIntentosFallidos()).isEqualTo(4);
        assertThat(usuario.getBloqueado()).isFalse();

        assertThatThrownBy(() -> servicio.verificar(req(pendiente, "TOTP", "000000")))
                .isInstanceOf(SegundoFactorInvalidoException.class);
        assertThat(usuario.getBloqueado()).isTrue();
        // Bloqueado: ni siquiera con un código válido
        assertThatThrownBy(() -> servicio.verificar(req(pendiente, "TOTP", "123456")))
                .isInstanceOf(ValidacionNegocioException.class).hasMessageContaining("bloqueada");
        verifyNoInteractions(sesionAccesoService);
    }

    // ───────── Escenario 2: solo correo ─────────

    @Test
    @DisplayName("2) Sin Google Authenticator pero con correo activo: envía el código por correo y lo pide")
    void soloCorreoEnviaCodigo() {
        usuario.setCorreo2faHabilitado(true);

        AuthResponseDTO r = servicio.iniciar(usuario);

        assertThat(r.getEstado()).isEqualTo(AuthResponseDTO.SEGUNDO_FACTOR_REQUERIDO);
        assertThat(r.getMetodos()).containsExactly("EMAIL");
        assertThat(r.getCorreoEnmascarado()).isEqualTo("l***a@example.com");
        assertThat(r.getCorreoEnviado()).isTrue();
        assertThat(r.getToken()).isNull();
        String codigo = ultimoCodigoEnviado();
        assertThat(codigo).matches("\\d{6}");
        // Solo se guarda el hash, nunca el código
        assertThat(codigos).singleElement().satisfies(c -> {
            assertThat(c.getCodigoHash()).doesNotContain(codigo);
            assertThat(c.getProposito()).isEqualTo(Proposito.LOGIN);
        });

        AuthResponseDTO acceso = servicio.verificar(req(r.getTokenPendiente(), "EMAIL", codigo));
        assertThat(acceso.getToken()).isEqualTo("jwt.de.acceso");
        // Un solo uso
        assertThatThrownBy(() -> servicio.verificar(req(r.getTokenPendiente(), "EMAIL", codigo)))
                .isInstanceOf(SegundoFactorInvalidoException.class).hasMessageContaining("No hay un código vigente");
    }

    @Test
    @DisplayName("Si el proveedor no confirma el correo: no queda código vigente, se informa el error y se puede reenviar")
    void correoNoEnviadoSeInformaYPermiteReenviar() {
        usuario.setCorreo2faHabilitado(true);
        doThrow(new CorreoNoEnviadoException("No pudimos enviar el código a tu correo en este momento."))
                .when(emailService).enviarCodigoSeguridad(anyString(), any(), anyString(), anyString(), anyString(),
                        anyInt(), anyInt());

        AuthResponseDTO r = servicio.iniciar(usuario);

        // El login sigue pendiente (sin token de acceso) y el mensaje no dice que el código se envió
        assertThat(r.getEstado()).isEqualTo(AuthResponseDTO.SEGUNDO_FACTOR_REQUERIDO);
        assertThat(r.getToken()).isNull();
        assertThat(r.getMensaje()).contains("No pudimos enviar el código").contains("Reenviar");
        assertThat(r.getCorreoEnviado()).isFalse();
        assertThat(codigos).isEmpty();

        // El reenvío explícito propaga el error (HTTP 503) y tampoco deja código vigente
        assertThatThrownBy(() -> servicio.enviarCodigoCorreo(r.getTokenPendiente()))
                .isInstanceOf(CorreoNoEnviadoException.class);
        assertThat(codigos).isEmpty();

        // Cuando el proveedor vuelve a responder, el reenvío funciona sin esperar (no hubo código previo)
        doNothing().when(emailService).enviarCodigoSeguridad(anyString(), any(), anyString(), anyString(), anyString(),
                anyInt(), anyInt());
        servicio.enviarCodigoCorreo(r.getTokenPendiente());
        assertThat(codigos).hasSize(1);
        AuthResponseDTO acceso = servicio.verificar(req(r.getTokenPendiente(), "EMAIL", ultimoCodigoEnviado()));
        assertThat(acceso.getToken()).isEqualTo("jwt.de.acceso");
    }

    @Test
    @DisplayName("4) Código de correo incorrecto: rechaza e informa los intentos restantes; al 5.º se invalida")
    void correoIncorrecto() {
        usuario.setCorreo2faHabilitado(true);
        String pendiente = servicio.iniciar(usuario).getTokenPendiente();
        String correcto = ultimoCodigoEnviado();
        String incorrecto = correcto.equals("111111") ? "222222" : "111111";

        assertThatThrownBy(() -> servicio.verificar(req(pendiente, "EMAIL", incorrecto)))
                .isInstanceOf(SegundoFactorInvalidoException.class).hasMessageContaining("Te quedan 4 intentos");
        assertThat(usuario.getIntentosFallidos()).isEqualTo(1);

        usuario.setIntentosFallidos(0); // aísla el límite por código del bloqueo de la cuenta
        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> servicio.verificar(req(pendiente, "EMAIL", incorrecto)))
                    .isInstanceOf(SegundoFactorInvalidoException.class);
        }
        usuario.setIntentosFallidos(0);
        assertThatThrownBy(() -> servicio.verificar(req(pendiente, "EMAIL", incorrecto)))
                .hasMessageContaining("Se agotaron los intentos");
        assertThatThrownBy(() -> servicio.verificar(req(pendiente, "EMAIL", correcto)))
                .hasMessageContaining("No hay un código vigente");
        verifyNoInteractions(sesionAccesoService);
    }

    @Test
    @DisplayName("5) Código de correo expirado: rechaza el acceso")
    void correoExpirado() {
        usuario.setCorreo2faHabilitado(true);
        String pendiente = servicio.iniciar(usuario).getTokenPendiente();
        String codigo = ultimoCodigoEnviado();
        codigos.forEach(c -> c.setFechaExpiracion(LocalDateTime.now().minusSeconds(1)));

        assertThatThrownBy(() -> servicio.verificar(req(pendiente, "EMAIL", codigo)))
                .isInstanceOf(SegundoFactorInvalidoException.class).hasMessageContaining("expiró");
        verifyNoInteractions(sesionAccesoService);
    }

    @Test
    @DisplayName("5) Token pendiente expirado o falsificado: rechaza el acceso")
    void tokenPendienteExpiradoOFalso() {
        usuario.setTotpHabilitado(true);
        String expirado = jwtUtil.generarTokenPendiente("lizeth", "VERIFICACION", -1);
        assertThatThrownBy(() -> servicio.verificar(req(expirado, "TOTP", "123456")))
                .isInstanceOf(CredencialesInvalidasException.class).hasMessageContaining("expiró");

        String tokenDeAcceso = jwtUtil.generateToken("lizeth", 1L);
        assertThatThrownBy(() -> servicio.verificar(req(tokenDeAcceso, "TOTP", "123456")))
                .isInstanceOf(CredencialesInvalidasException.class);
        assertThatThrownBy(() -> servicio.verificar(req("no.es.un.jwt", "TOTP", "123456")))
                .isInstanceOf(CredencialesInvalidasException.class);
        assertThatThrownBy(() -> servicio.verificar(req(" ", "TOTP", "123456")))
                .isInstanceOf(CredencialesInvalidasException.class);
        verifyNoInteractions(totpUsuarioService, sesionAccesoService);
    }

    @Test
    @DisplayName("Con ambos métodos se sugiere TOTP y el usuario puede pedir el código por correo")
    void ambosMetodos() {
        usuario.setTotpHabilitado(true);
        usuario.setCorreo2faHabilitado(true);

        AuthResponseDTO r = servicio.iniciar(usuario);
        assertThat(r.getMetodos()).containsExactly("TOTP", "EMAIL");
        assertThat(r.getMetodoSugerido()).isEqualTo("TOTP");
        verifyNoInteractions(emailService);

        servicio.enviarCodigoCorreo(r.getTokenPendiente());
        assertThat(servicio.verificar(req(r.getTokenPendiente(), "EMAIL", ultimoCodigoEnviado())).getToken())
                .isEqualTo("jwt.de.acceso");
    }

    @Test
    @DisplayName("No permite usar un método que el usuario no tiene activo")
    void metodoNoActivo() {
        usuario.setTotpHabilitado(true);
        String pendiente = servicio.iniciar(usuario).getTokenPendiente();

        assertThatThrownBy(() -> servicio.enviarCodigoCorreo(pendiente)).hasMessageContaining("no está activada");
        assertThatThrownBy(() -> servicio.verificar(req(pendiente, "EMAIL", "123456"))).hasMessageContaining("no está activada");
        assertThatThrownBy(() -> servicio.verificar(req(pendiente, "OTRO", "123456"))).hasMessageContaining("TOTP o EMAIL");
        assertThatThrownBy(() -> servicio.verificar(req(pendiente, "TOTP", "12"))).hasMessageContaining("6 dígitos");

        usuario.setTotpHabilitado(false);
        usuario.setCorreo2faHabilitado(true);
        String pendiente2 = jwtUtil.generarTokenPendiente("lizeth", "VERIFICACION", 600);
        assertThatThrownBy(() -> servicio.verificar(req(pendiente2, "TOTP", "123456"))).hasMessageContaining("no está activado");
    }

    // ───────── Escenario 3: sin ningún método → configuración obligatoria ─────────

    @Test
    @DisplayName("3) Sin ningún segundo factor: exige configurarlo y no entrega token de acceso")
    void sinMetodoExigeConfiguracion() {
        AuthResponseDTO r = servicio.iniciar(usuario);

        assertThat(r.getEstado()).isEqualTo(AuthResponseDTO.CONFIGURACION_2FA_REQUERIDA);
        assertThat(r.getToken()).isNull();
        assertThat(r.getMetodos()).containsExactly("EMAIL", "TOTP");
        // No puede "verificar" sin haber configurado
        assertThatThrownBy(() -> servicio.verificar(req(r.getTokenPendiente(), "EMAIL", "123456")))
                .hasMessageContaining("configurar");
        verifyNoInteractions(sesionAccesoService);
    }

    @Test
    @DisplayName("3) Configuración por correo: activa el método y entonces da acceso")
    void configurarCorreo() {
        String pendiente = servicio.iniciar(usuario).getTokenPendiente();
        servicio.enviarCodigoCorreo(pendiente);
        String codigo = ultimoCodigoEnviado();

        assertThatThrownBy(() -> servicio.activar(req(pendiente, "EMAIL", codigo.equals("111111") ? "222222" : "111111")))
                .isInstanceOf(SegundoFactorInvalidoException.class);
        assertThat(usuario.getCorreo2faHabilitado()).isFalse();

        AuthResponseDTO r = servicio.activar(req(pendiente, "EMAIL", codigo));
        assertThat(usuario.getCorreo2faHabilitado()).isTrue();
        assertThat(r.getToken()).isEqualTo("jwt.de.acceso");
    }

    @Test
    @DisplayName("3) Configuración con Google Authenticator: exige también el código del correo (la contraseña sola no basta)")
    void configurarTotpExigeCorreo() {
        String pendiente = servicio.iniciar(usuario).getTokenPendiente();
        when(totpUsuarioService.configurar("lizeth")).thenReturn(TotpConfiguracionResponseDTO.builder().secreto("ABC").build());
        assertThat(servicio.configurarTotp(pendiente).getSecreto()).isEqualTo("ABC");

        // Sin código del correo: rechazado aunque el código de la app fuera válido
        assertThatThrownBy(() -> servicio.activar(req(pendiente, "TOTP", "123456")))
                .hasMessageContaining("código que enviamos a tu correo");
        verify(totpUsuarioService, never()).confirmarVinculacion(any(), any());

        servicio.enviarCodigoCorreo(pendiente);
        String codigoCorreo = ultimoCodigoEnviado();

        // Código de la app incorrecto: no activa y no consume el código del correo
        when(totpUsuarioService.confirmarVinculacion(usuario, "000000")).thenReturn(false);
        DosFactoresRequestDTO malo = req(pendiente, "TOTP", "000000");
        malo.setCodigoCorreo(codigoCorreo);
        assertThatThrownBy(() -> servicio.activar(malo)).isInstanceOf(SegundoFactorInvalidoException.class);

        when(totpUsuarioService.confirmarVinculacion(usuario, "123456")).thenAnswer(inv -> {
            usuario.setTotpHabilitado(true);
            return true;
        });
        DosFactoresRequestDTO bueno = req(pendiente, "TOTP", "123456");
        bueno.setCodigoCorreo(codigoCorreo);
        assertThat(servicio.activar(bueno).getToken()).isEqualTo("jwt.de.acceso");
        assertThat(usuario.getTotpHabilitado()).isTrue();
        assertThat(codigos).allMatch(CodigoDosFactores::getConsumido);
    }

    @Test
    @DisplayName("Los endpoints de configuración no sirven a quien ya tiene segundo factor")
    void configuracionSoloSinMetodo() {
        usuario.setTotpHabilitado(true);
        String pendiente = servicio.iniciar(usuario).getTokenPendiente();
        assertThatThrownBy(() -> servicio.configurarTotp(pendiente)).hasMessageContaining("ya tiene");
        assertThatThrownBy(() -> servicio.activar(req(pendiente, "EMAIL", "123456"))).hasMessageContaining("ya tiene");
    }

    // ───────── Fuerza bruta en el envío ─────────

    @Test
    @DisplayName("Reenvío de códigos limitado: 30 s entre envíos y máximo 5 cada 15 minutos")
    void limiteDeReenvio() {
        String pendiente = servicio.iniciar(usuario).getTokenPendiente();
        servicio.enviarCodigoCorreo(pendiente);
        assertThatThrownBy(() -> servicio.enviarCodigoCorreo(pendiente)).hasMessageContaining("Espera");

        for (int i = 0; i < 4; i++) {
            envejecerCodigos();
            servicio.enviarCodigoCorreo(pendiente);
        }
        envejecerCodigos();
        assertThatThrownBy(() -> servicio.enviarCodigoCorreo(pendiente)).hasMessageContaining("demasiados códigos");
        // Solo el último código queda vigente
        assertThat(codigos.stream().filter(c -> !c.getConsumido())).hasSize(1);
    }

    @Test
    @DisplayName("Login con correo dentro de la espera de reenvío: sigue pendiente sin fallar")
    void loginDentroDeLaEspera() {
        usuario.setCorreo2faHabilitado(true);
        servicio.iniciar(usuario);
        AuthResponseDTO segundo = servicio.iniciar(usuario);
        assertThat(segundo.getEstado()).isEqualTo(AuthResponseDTO.SEGUNDO_FACTOR_REQUERIDO);
        assertThat(segundo.getMensaje()).contains("Espera");
    }

    @Test
    @DisplayName("Usuario sin correo, inactivo o con cliente inactivo")
    void validacionesDeUsuario() {
        usuario.getCliente().setCorreo(null);
        String pendiente = servicio.iniciar(usuario).getTokenPendiente();
        assertThatThrownBy(() -> servicio.enviarCodigoCorreo(pendiente)).hasMessageContaining("no tiene un correo");

        usuario.setActivo(false);
        assertThatThrownBy(() -> servicio.enviarCodigoCorreo(pendiente)).hasMessageContaining("inactiva");
        usuario.setActivo(true);
        usuario.getCliente().setActivo(false);
        assertThatThrownBy(() -> servicio.enviarCodigoCorreo(pendiente)).hasMessageContaining("cliente");

        when(usuarioRepository.findByUsername("fantasma")).thenReturn(Optional.empty());
        String ajeno = jwtUtil.generarTokenPendiente("fantasma", "VERIFICACION", 600);
        assertThatThrownBy(() -> servicio.enviarCodigoCorreo(ajeno)).isInstanceOf(CredencialesInvalidasException.class);
    }

    // ───────── Gestión con sesión iniciada ─────────

    @Test
    @DisplayName("Gestión: estado, activar y desactivar el correo manteniendo al menos un método")
    void gestionCorreo() {
        assertThat(servicio.estado("lizeth")).containsEntry("totp", false).containsEntry("correo", false);

        assertThat(servicio.enviarCodigoGestion("lizeth")).isEqualTo("l***a@example.com");
        servicio.activarCorreo("lizeth", ultimoCodigoEnviado());
        assertThat(usuario.getCorreo2faHabilitado()).isTrue();
        assertThatThrownBy(() -> servicio.activarCorreo("lizeth", "123456")).hasMessageContaining("ya está activa");

        // Único método: no se puede desactivar
        assertThatThrownBy(() -> servicio.desactivarCorreo("lizeth", "123456")).hasMessageContaining("al menos un método");

        usuario.setTotpHabilitado(true);
        envejecerCodigos();
        servicio.enviarCodigoGestion("lizeth");
        servicio.desactivarCorreo("lizeth", ultimoCodigoEnviado());
        assertThat(usuario.getCorreo2faHabilitado()).isFalse();
        assertThatThrownBy(() -> servicio.desactivarCorreo("lizeth", "123456")).hasMessageContaining("no está activa");
    }
}

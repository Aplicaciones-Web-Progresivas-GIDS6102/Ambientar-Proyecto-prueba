package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.dto.AuthResponseDTO;
import com.proyecto.servicios.dto.DosFactoresRequestDTO;
import com.proyecto.servicios.dto.TotpConfiguracionResponseDTO;
import com.proyecto.servicios.entity.CodigoDosFactores;
import com.proyecto.servicios.entity.CodigoDosFactores.Proposito;
import com.proyecto.servicios.entity.Usuario;
import com.proyecto.servicios.exception.CorreoNoEnviadoException;
import com.proyecto.servicios.exception.CredencialesInvalidasException;
import com.proyecto.servicios.exception.SegundoFactorInvalidoException;
import com.proyecto.servicios.exception.UsuarioNoEncontradoException;
import com.proyecto.servicios.exception.ValidacionNegocioException;
import com.proyecto.servicios.repositorys.CodigoDosFactoresRepository;
import com.proyecto.servicios.repositorys.UsuarioRepository;
import com.proyecto.servicios.security.JwtUtil;
import com.proyecto.servicios.service.*;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Segundo factor obligatorio del inicio de sesión.
 * <ul>
 *   <li>La contraseña correcta solo produce un token temporal PRE_2FA (10 min) que no da acceso a la API.</li>
 *   <li>El JWT de acceso y la sesión se emiten únicamente al validar el segundo factor en el servidor.</li>
 *   <li>Cada fallo del segundo factor cuenta como intento fallido del usuario: al 5.º se bloquea la cuenta.</li>
 *   <li>Códigos por correo: 6 dígitos (SecureRandom), hash BCrypt, un solo uso, vigencia limitada, máximo 5 intentos,
 *   reenvío cada 30 s y como máximo 5 códigos por usuario cada 15 min.</li>
 *   <li>Quien no tiene ningún segundo factor debe configurarlo antes de acceder; para activar Google Authenticator en
 *   ese momento también se exige el código del correo, de modo que la contraseña sola nunca basta.</li>
 * </ul>
 */
@Service
@Slf4j
public class DosFactoresServiceImpl implements DosFactoresService {

    static final long VIGENCIA_TOKEN_PENDIENTE_SEGUNDOS = 600;
    static final int MAX_INTENTOS_CODIGO = 5;
    static final int MAX_FALLOS_USUARIO = 5;
    static final long ESPERA_REENVIO_SEGUNDOS = 30;
    static final int MAX_CODIGOS_POR_VENTANA = 5;
    static final long VENTANA_CODIGOS_MINUTOS = 15;

    private final UsuarioRepository usuarioRepository;
    private final CodigoDosFactoresRepository codigoRepository;
    private final TotpUsuarioService totpUsuarioService;
    private final SesionAccesoService sesionAccesoService;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final SecureRandom secureRandom = new SecureRandom();

    private int vigenciaCodigoMinutos = 5;

    public DosFactoresServiceImpl(UsuarioRepository usuarioRepository,
                                  CodigoDosFactoresRepository codigoRepository,
                                  TotpUsuarioService totpUsuarioService,
                                  SesionAccesoService sesionAccesoService,
                                  EmailService emailService,
                                  PasswordEncoder passwordEncoder,
                                  JwtUtil jwtUtil) {
        this.usuarioRepository = usuarioRepository;
        this.codigoRepository = codigoRepository;
        this.totpUsuarioService = totpUsuarioService;
        this.sesionAccesoService = sesionAccesoService;
        this.emailService = emailService;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
    }

    @Value("${brevo.otp.validity-minutes:5}")
    void setVigenciaCodigoMinutos(int minutos) {
        this.vigenciaCodigoMinutos = minutos > 0 ? minutos : 5;
    }

    // ───────────────── Inicio de sesión ─────────────────

    @Override
    @Transactional
    public AuthResponseDTO iniciar(Usuario usuario) {
        List<String> metodos = metodosActivos(usuario);
        String correo = enmascarar(correoDe(usuario));

        if (metodos.isEmpty()) {
            log.info("Usuario {} sin segundo factor: se exige configurarlo antes de acceder.", usuario.getUsername());
            return pendiente(usuario, ETAPA_CONFIGURACION, AuthResponseDTO.CONFIGURACION_2FA_REQUERIDA,
                    List.of(METODO_EMAIL, METODO_TOTP), METODO_EMAIL, correo,
                    "Por seguridad debes configurar la verificación en dos pasos antes de entrar.");
        }

        String sugerido = metodos.contains(METODO_TOTP) ? METODO_TOTP : METODO_EMAIL;
        String mensaje;
        Boolean correoEnviado = null;
        if (METODO_EMAIL.equals(sugerido)) {
            try {
                generarYEnviar(usuario, Proposito.LOGIN);
                correoEnviado = true;
                mensaje = "Te enviamos un código de verificación a " + correo + ".";
            } catch (ValidacionNegocioException e) {
                // Límite de reenvío: el inicio de sesión sigue pendiente con el código enviado antes.
                correoEnviado = true;
                mensaje = e.getMessage() + " Revisa el último código que te enviamos a " + correo + ".";
            } catch (CorreoNoEnviadoException e) {
                correoEnviado = false;
                // El inicio de sesión sigue pendiente; el usuario puede pedir otro código con "Reenviar código".
                mensaje = e.getMessage() + " Usa «Reenviar código».";
            }
        } else {
            mensaje = "Escribe el código de 6 dígitos de Google Authenticator.";
        }
        AuthResponseDTO respuesta = pendiente(usuario, ETAPA_VERIFICACION, AuthResponseDTO.SEGUNDO_FACTOR_REQUERIDO,
                metodos, sugerido, correo, mensaje);
        respuesta.setCorreoEnviado(correoEnviado);
        return respuesta;
    }

    @Override
    @Transactional
    public AuthResponseDTO enviarCodigoCorreo(String tokenPendiente) {
        Pendiente p = validarPendiente(tokenPendiente);
        Proposito proposito;
        if (ETAPA_VERIFICACION.equals(p.etapa())) {
            if (!Boolean.TRUE.equals(p.usuario().getCorreo2faHabilitado())) {
                throw new ValidacionNegocioException("La verificación por correo no está activada en tu cuenta. "
                        + "Usa Google Authenticator.");
            }
            proposito = Proposito.LOGIN;
        } else {
            proposito = Proposito.CONFIGURACION;
        }
        generarYEnviar(p.usuario(), proposito);
        String correo = enmascarar(correoDe(p.usuario()));
        return AuthResponseDTO.builder()
                .mensaje("Te enviamos un código de verificación a " + correo + ".")
                .correoEnmascarado(correo)
                .build();
    }

    @Override
    @Transactional(noRollbackFor = SegundoFactorInvalidoException.class)
    public AuthResponseDTO verificar(DosFactoresRequestDTO request) {
        Pendiente p = validarPendiente(request.getTokenPendiente());
        if (!ETAPA_VERIFICACION.equals(p.etapa())) {
            throw new ValidacionNegocioException("Primero debes configurar la verificación en dos pasos.");
        }
        Usuario usuario = p.usuario();
        String codigo = exigirCodigo(request.getCodigo());

        if (METODO_TOTP.equals(request.getMetodo())) {
            if (!Boolean.TRUE.equals(usuario.getTotpHabilitado())) {
                throw new ValidacionNegocioException("Google Authenticator no está activado en tu cuenta.");
            }
            if (!totpUsuarioService.validarCodigoLogin(usuario, codigo)) {
                registrarFallo(usuario);
                throw new SegundoFactorInvalidoException(
                        "El código de Google Authenticator es incorrecto, expiró o ya fue utilizado.");
            }
        } else if (METODO_EMAIL.equals(request.getMetodo())) {
            if (!Boolean.TRUE.equals(usuario.getCorreo2faHabilitado())) {
                throw new ValidacionNegocioException("La verificación por correo no está activada en tu cuenta.");
            }
            validarCodigoCorreo(usuario, codigo, Proposito.LOGIN, true, true);
        } else {
            throw new ValidacionNegocioException("Indica el método de verificación: TOTP o EMAIL.");
        }
        return sesionAccesoService.emitir(usuario);
    }

    @Override
    @Transactional
    public TotpConfiguracionResponseDTO configurarTotp(String tokenPendiente) {
        Pendiente p = validarPendiente(tokenPendiente);
        exigirConfiguracion(p);
        return totpUsuarioService.configurar(p.usuario().getUsername());
    }

    @Override
    @Transactional(noRollbackFor = SegundoFactorInvalidoException.class)
    public AuthResponseDTO activar(DosFactoresRequestDTO request) {
        Pendiente p = validarPendiente(request.getTokenPendiente());
        exigirConfiguracion(p);
        Usuario usuario = p.usuario();
        String codigo = exigirCodigo(request.getCodigo());

        if (METODO_EMAIL.equals(request.getMetodo())) {
            validarCodigoCorreo(usuario, codigo, Proposito.CONFIGURACION, true, true);
            usuario.setCorreo2faHabilitado(true);
            usuarioRepository.save(usuario);
            log.info("Verificación por correo activada para usuario: {}", usuario.getUsername());
        } else if (METODO_TOTP.equals(request.getMetodo())) {
            // La contraseña sola no basta para vincular un autenticador: se exige además el código del correo.
            String codigoCorreo = request.getCodigoCorreo();
            if (codigoCorreo == null || !codigoCorreo.matches("^\\d{6}$")) {
                throw new ValidacionNegocioException(
                        "Para activar Google Authenticator escribe también el código que enviamos a tu correo.");
            }
            CodigoDosFactores registro = validarCodigoCorreo(usuario, codigoCorreo, Proposito.CONFIGURACION, false, true);
            if (!totpUsuarioService.confirmarVinculacion(usuario, codigo)) {
                registrarFallo(usuario);
                throw new SegundoFactorInvalidoException(
                        "El código de Google Authenticator es incorrecto o expiró. Revisa que escaneaste el QR más reciente.");
            }
            usuarioRepository.save(usuario);
            registro.setConsumido(true);
            codigoRepository.save(registro);
        } else {
            throw new ValidacionNegocioException("Indica el método a configurar: TOTP o EMAIL.");
        }
        return sesionAccesoService.emitir(usuario);
    }

    // ───────────────── Gestión con sesión iniciada ─────────────────

    @Override
    @Transactional(readOnly = true)
    public Map<String, Boolean> estado(String username) {
        Usuario usuario = buscar(username);
        Map<String, Boolean> estado = new LinkedHashMap<>();
        estado.put("totp", Boolean.TRUE.equals(usuario.getTotpHabilitado()));
        estado.put("correo", Boolean.TRUE.equals(usuario.getCorreo2faHabilitado()));
        return estado;
    }

    @Override
    @Transactional
    public String enviarCodigoGestion(String username) {
        Usuario usuario = buscar(username);
        generarYEnviar(usuario, Proposito.GESTION);
        return enmascarar(correoDe(usuario));
    }

    @Override
    @Transactional(noRollbackFor = SegundoFactorInvalidoException.class)
    public void activarCorreo(String username, String codigo) {
        Usuario usuario = buscar(username);
        if (Boolean.TRUE.equals(usuario.getCorreo2faHabilitado())) {
            throw new ValidacionNegocioException("La verificación por correo ya está activa.");
        }
        validarCodigoCorreo(usuario, exigirCodigo(codigo), Proposito.GESTION, true, false);
        usuario.setCorreo2faHabilitado(true);
        usuarioRepository.save(usuario);
    }

    @Override
    @Transactional(noRollbackFor = SegundoFactorInvalidoException.class)
    public void desactivarCorreo(String username, String codigo) {
        Usuario usuario = buscar(username);
        if (!Boolean.TRUE.equals(usuario.getCorreo2faHabilitado())) {
            throw new ValidacionNegocioException("La verificación por correo no está activa.");
        }
        if (!Boolean.TRUE.equals(usuario.getTotpHabilitado())) {
            throw new ValidacionNegocioException("Debes mantener al menos un método de verificación en dos pasos. "
                    + "Activa Google Authenticator antes de desactivar la verificación por correo.");
        }
        validarCodigoCorreo(usuario, exigirCodigo(codigo), Proposito.GESTION, true, false);
        usuario.setCorreo2faHabilitado(false);
        usuarioRepository.save(usuario);
    }

    // ───────────────── Utilidades ─────────────────

    record Pendiente(Usuario usuario, String etapa) {
    }

    /** Valida el token temporal PRE_2FA y el estado del usuario. */
    Pendiente validarPendiente(String tokenPendiente) {
        if (tokenPendiente == null || tokenPendiente.isBlank()) {
            throw new CredencialesInvalidasException("La verificación expiró o no es válida. Inicia sesión de nuevo.");
        }
        Claims claims;
        try {
            claims = jwtUtil.validarTokenPendiente(tokenPendiente);
        } catch (ExpiredJwtException e) {
            throw new CredencialesInvalidasException("El tiempo para completar la verificación expiró. Inicia sesión de nuevo.");
        } catch (JwtException | IllegalArgumentException e) {
            throw new CredencialesInvalidasException("La verificación expiró o no es válida. Inicia sesión de nuevo.");
        }
        Usuario usuario = usuarioRepository.findByUsername(claims.getSubject())
                .orElseThrow(() -> new CredencialesInvalidasException("La verificación no es válida. Inicia sesión de nuevo."));
        if (Boolean.TRUE.equals(usuario.getBloqueado()) || Boolean.FALSE.equals(usuario.getActivo())) {
            throw new ValidacionNegocioException("La cuenta de usuario se encuentra bloqueada o inactiva.");
        }
        if (usuario.getCliente() == null || Boolean.FALSE.equals(usuario.getCliente().getActivo())) {
            throw new ValidacionNegocioException("El cliente asociado no se encuentra activo.");
        }
        String etapa = claims.get(JwtUtil.CLAIM_ETAPA, String.class);
        return new Pendiente(usuario, etapa);
    }

    private static void exigirConfiguracion(Pendiente p) {
        if (!ETAPA_CONFIGURACION.equals(p.etapa())) {
            throw new ValidacionNegocioException("Tu cuenta ya tiene verificación en dos pasos. Usa la verificación normal.");
        }
    }

    private static String exigirCodigo(String codigo) {
        if (codigo == null || !codigo.matches("^\\d{6}$")) {
            throw new ValidacionNegocioException("El código debe tener exactamente 6 dígitos.");
        }
        return codigo;
    }

    static List<String> metodosActivos(Usuario usuario) {
        List<String> metodos = new ArrayList<>();
        if (Boolean.TRUE.equals(usuario.getTotpHabilitado())) metodos.add(METODO_TOTP);
        if (Boolean.TRUE.equals(usuario.getCorreo2faHabilitado())) metodos.add(METODO_EMAIL);
        return metodos;
    }

    private AuthResponseDTO pendiente(Usuario usuario, String etapa, String estado, List<String> metodos,
                                      String sugerido, String correo, String mensaje) {
        return AuthResponseDTO.builder()
                .estado(estado)
                .tokenPendiente(jwtUtil.generarTokenPendiente(usuario.getUsername(), etapa, VIGENCIA_TOKEN_PENDIENTE_SEGUNDOS))
                .tokenPendienteExpiraEnSegundos(VIGENCIA_TOKEN_PENDIENTE_SEGUNDOS)
                .username(usuario.getUsername())
                .metodos(metodos)
                .metodoSugerido(sugerido)
                .correoEnmascarado(correo)
                .mensaje(mensaje)
                .build();
    }

    /** Genera un código nuevo (invalidando los anteriores del mismo propósito) y lo envía por correo. */
    void generarYEnviar(Usuario usuario, Proposito proposito) {
        String correo = correoDe(usuario);
        if (correo == null || correo.isBlank()) {
            throw new ValidacionNegocioException("Tu cuenta no tiene un correo registrado para enviar el código.");
        }
        LocalDateTime ahora = LocalDateTime.now();
        codigoRepository.findFirstByUsuarioIdOrderByFechaCreacionDesc(usuario.getId()).ifPresent(ultimo -> {
            long transcurridos = Duration.between(ultimo.getFechaCreacion(), ahora).getSeconds();
            if (transcurridos < ESPERA_REENVIO_SEGUNDOS) {
                throw new ValidacionNegocioException("Espera " + (ESPERA_REENVIO_SEGUNDOS - transcurridos)
                        + " segundos antes de solicitar otro código.");
            }
        });
        long recientes = codigoRepository.countByUsuarioIdAndFechaCreacionAfter(
                usuario.getId(), ahora.minusMinutes(VENTANA_CODIGOS_MINUTOS));
        if (recientes >= MAX_CODIGOS_POR_VENTANA) {
            throw new ValidacionNegocioException("Solicitaste demasiados códigos. Intenta de nuevo en "
                    + VENTANA_CODIGOS_MINUTOS + " minutos.");
        }

        for (CodigoDosFactores previo : codigoRepository.findAllByUsuarioIdAndPropositoAndConsumidoFalse(usuario.getId(), proposito)) {
            previo.setConsumido(true);
            codigoRepository.save(previo);
        }

        String codigo = String.valueOf(100000 + secureRandom.nextInt(900000));
        CodigoDosFactores registro = codigoRepository.save(CodigoDosFactores.builder()
                .usuarioId(usuario.getId())
                .codigoHash(passwordEncoder.encode(codigo))
                .proposito(proposito)
                .intentos(0)
                .consumido(false)
                .fechaCreacion(ahora)
                .fechaExpiracion(ahora.plusMinutes(vigenciaCodigoMinutos))
                .build());

        String nombre = usuario.getCliente() != null ? usuario.getCliente().getNombre() : usuario.getUsername();
        String accion = proposito == Proposito.LOGIN
                ? OtpCorreoPlantilla.ACCION_INICIO_SESION : OtpCorreoPlantilla.ACCION_ACTIVAR_CORREO;
        String descripcion = proposito == Proposito.LOGIN
                ? "Inicio de sesión en tu cuenta" : "Activación de la verificación en dos pasos";
        try {
            emailService.enviarCodigoSeguridad(correo, nombre, codigo, accion, descripcion,
                    vigenciaCodigoMinutos, MAX_INTENTOS_CODIGO);
        } catch (RuntimeException e) {
            // El código nunca llegó: se elimina para que no cuente en la espera de reenvío ni quede vigente.
            codigoRepository.delete(registro);
            throw e instanceof CorreoNoEnviadoException ? e
                    : new CorreoNoEnviadoException("No pudimos enviar el código a tu correo. Intenta de nuevo en unos minutos.");
        }
        log.info("Código 2FA por correo ({}) enviado para usuario {}", proposito, usuario.getUsername());
    }

    /**
     * Valida el último código vigente del propósito. Lanza SegundoFactorInvalidoException con el motivo
     * (incorrecto, expirado, intentos agotados o inexistente).
     *
     * @param consumir     marcar el código como usado si es correcto.
     * @param cuentaFallos sumar el fallo a los intentos del usuario (bloqueo al 5.º), usado en el inicio de sesión.
     */
    CodigoDosFactores validarCodigoCorreo(Usuario usuario, String codigo, Proposito proposito,
                                          boolean consumir, boolean cuentaFallos) {
        CodigoDosFactores registro = codigoRepository
                .findFirstByUsuarioIdAndPropositoAndConsumidoFalseOrderByFechaCreacionDesc(usuario.getId(), proposito)
                .orElseThrow(() -> new SegundoFactorInvalidoException(
                        "No hay un código vigente. Solicita uno nuevo."));

        if (registro.getFechaExpiracion().isBefore(LocalDateTime.now())) {
            registro.setConsumido(true);
            codigoRepository.save(registro);
            throw new SegundoFactorInvalidoException("El código expiró. Solicita uno nuevo.");
        }

        if (!passwordEncoder.matches(codigo, registro.getCodigoHash())) {
            int intentos = registro.getIntentos() + 1;
            registro.setIntentos(intentos);
            if (intentos >= MAX_INTENTOS_CODIGO) {
                registro.setConsumido(true);
            }
            codigoRepository.save(registro);
            if (cuentaFallos) {
                registrarFallo(usuario);
            }
            throw new SegundoFactorInvalidoException(intentos >= MAX_INTENTOS_CODIGO
                    ? "Se agotaron los intentos para este código. Solicita uno nuevo."
                    : "El código es incorrecto. Te quedan " + (MAX_INTENTOS_CODIGO - intentos) + " intentos.");
        }

        if (consumir) {
            registro.setConsumido(true);
            codigoRepository.save(registro);
        }
        return registro;
    }

    /** Un fallo del segundo factor cuenta como intento fallido del usuario; al 5.º se bloquea la cuenta. */
    void registrarFallo(Usuario usuario) {
        int intentos = (usuario.getIntentosFallidos() != null ? usuario.getIntentosFallidos() : 0) + 1;
        usuario.setIntentosFallidos(intentos);
        if (intentos >= MAX_FALLOS_USUARIO) {
            usuario.setBloqueado(true);
            log.warn("Usuario {} bloqueado por intentos fallidos de verificación en dos pasos.", usuario.getUsername());
        }
        usuarioRepository.save(usuario);
    }

    private Usuario buscar(String username) {
        return usuarioRepository.findByUsername(username)
                .orElseThrow(() -> new UsuarioNoEncontradoException("Usuario no encontrado."));
    }

    private static String correoDe(Usuario usuario) {
        return usuario.getCliente() != null ? usuario.getCliente().getCorreo() : null;
    }

    static String enmascarar(String correo) {
        if (correo == null || !correo.contains("@")) {
            return "***";
        }
        int at = correo.indexOf('@');
        String u = correo.substring(0, at);
        String d = correo.substring(at);
        if (u.length() <= 2) {
            return u.charAt(0) + "***" + d;
        }
        return u.charAt(0) + "***" + u.charAt(u.length() - 1) + d;
    }
}

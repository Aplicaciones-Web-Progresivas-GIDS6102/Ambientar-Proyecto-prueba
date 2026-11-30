package com.proyecto.servicios.service.Impl;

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
import com.proyecto.servicios.service.AuthService;
import com.proyecto.servicios.service.DosFactoresService;
import com.proyecto.servicios.service.SesionAccesoService;
import com.proyecto.servicios.service.TotpUsuarioService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.proyecto.servicios.security.PoliticaContrasena;

import java.util.Arrays;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


@Service
@RequiredArgsConstructor
@Slf4j
public class AuthServiceImpl implements AuthService {

    private final UsuarioRepository usuarioRepository;
    private final ClienteRepository clienteRepository;
    private final PasswordEncoder passwordEncoder;
    private final TotpUsuarioService totpUsuarioService;
    private final DosFactoresService dosFactoresService;
    private final SesionAccesoService sesionAccesoService;

    /**
     * Primer factor (correo y contraseña). NUNCA emite el token de acceso por sí solo:
     * <ul>
     *   <li>Si el usuario tiene Google Authenticator activo y envía codigoTotp válido en la misma petición,
     *   se completan ambos factores y se emite el token (compatibilidad con clientes existentes).</li>
     *   <li>En cualquier otro caso devuelve un estado pendiente (segundo factor o configuración obligatoria)
     *   con un token temporal que no da acceso a la API.</li>
     * </ul>
     * Los intentos fallidos solo se restablecen al completar ambos factores, de modo que la contraseña correcta no
     * reinicia el límite de intentos del segundo factor.
     * noRollbackFor: el contador de intentos fallidos debe persistir aunque se rechace el acceso.
     */
    @Override
    @Transactional(noRollbackFor = CredencialesInvalidasException.class)
    public AuthResponseDTO login(LoginRequestDTO request) {
        String correo = request.getCorreo() != null ? request.getCorreo().trim() : "";
        log.info("Intento de inicio de sesión con correo: {}", correo);

        Usuario usuario = usuarioRepository.findByClienteCorreoIgnoreCase(correo)
                .orElseThrow(() -> new CredencialesInvalidasException("Correo o contraseña incorrectos."));

        int intentos = usuario.getIntentosFallidos() != null ? usuario.getIntentosFallidos() : 0;

        if (!passwordEncoder.matches(request.getPassword(), usuario.getPasswordHash())) {
            log.warn("Contraseña incorrecta para el correo: {}", correo);
            intentos++;
            usuario.setIntentosFallidos(intentos);
            if (intentos >= 5) {
                usuario.setBloqueado(true);
            }
            usuarioRepository.save(usuario);
            throw new CredencialesInvalidasException("Correo o contraseña incorrectos.");
        }

        if (Boolean.TRUE.equals(usuario.getBloqueado()) || Boolean.FALSE.equals(usuario.getActivo())) {
            throw new ValidacionNegocioException("La cuenta de usuario se encuentra bloqueada o inactiva.");
        }

        Cliente cliente = usuario.getCliente();
        if (cliente == null || Boolean.FALSE.equals(cliente.getActivo())) {
            throw new ValidacionNegocioException("El cliente asociado no se encuentra activo.");
        }

        // Ambos factores en una sola petición (solo Google Authenticator, validado en el servidor).
        String codigoTotp = request.getCodigoTotp();
        if (Boolean.TRUE.equals(usuario.getTotpHabilitado()) && codigoTotp != null && !codigoTotp.isBlank()) {
            if (!totpUsuarioService.validarCodigoLogin(usuario, codigoTotp.trim())) {
                log.warn("Código de Google Authenticator inválido para el correo: {}", correo);
                intentos++;
                usuario.setIntentosFallidos(intentos);
                if (intentos >= 5) {
                    usuario.setBloqueado(true);
                }
                usuarioRepository.save(usuario);
                throw new CredencialesInvalidasException("Código de Google Authenticator inválido o ya utilizado.");
            }
            return sesionAccesoService.emitir(usuario);
        }

        // Contraseña correcta: falta el segundo factor (o configurarlo). No se entrega token de acceso.
        return dosFactoresService.iniciar(usuario);
    }

    @Override
    @Transactional
    public UsuarioResponseDTO register(RegisterRequestDTO request) {
        String username = request.getUsername() != null ? request.getUsername().trim() : "";
        log.info("Registrando usuario '{}' para el cliente ID: {}", username, request.getClienteId());

        if (usuarioRepository.existsByUsername(username)) {
            throw new UsuarioYaExisteException("El nombre de usuario '" + username + "' ya está registrado.");
        }

        Cliente cliente = clienteRepository.findById(request.getClienteId())
                .orElseThrow(() -> new ClienteNoEncontradoException("No se encontró el cliente con ID: " + request.getClienteId()));

        return crearUsuarioParaCliente(cliente, username, request.getPassword());
    }

    @Override
    @Transactional
    public UsuarioResponseDTO crearUsuarioParaCliente(Cliente cliente, String usernameSolicitado, String password) {
        String username = usernameSolicitado != null ? usernameSolicitado.trim() : "";
        if (usuarioRepository.existsByUsername(username)) {
            throw new UsuarioYaExisteException("El nombre de usuario '" + username + "' ya está registrado.");
        }
        if (cliente.getId() != null && usuarioRepository.findByClienteId(cliente.getId()).isPresent()) {
            throw new ValidacionNegocioException("El cliente ya posee un usuario registrado.");
        }
        // Autoridad final de la política de contraseñas (aplica a /auth/register y al registro integral)
        List<String> faltantes = PoliticaContrasena.incumplimientos(password,
                Arrays.asList(username, cliente.getCorreo(), cliente.getNombre(), cliente.getApellidoPaterno()));
        if (!faltantes.isEmpty()) {
            throw new ValidacionNegocioException(PoliticaContrasena.mensaje(faltantes));
        }

        Usuario usuario = Usuario.builder()
                .cliente(cliente)
                .username(username)
                .passwordHash(passwordEncoder.encode(password))
                .activo(true)
                .intentosFallidos(0)
                .bloqueado(false)
                .build();

        Usuario guardado = usuarioRepository.save(usuario);
        log.info("Usuario creado exitosamente con ID: {}", guardado.getId());

        return UsuarioResponseDTO.builder()
                .id(guardado.getId())
                .clienteId(cliente.getId())
                .username(guardado.getUsername())
                .activo(guardado.getActivo())
                .fechaCreacion(guardado.getFechaCreacion())
                .build();
    }
}

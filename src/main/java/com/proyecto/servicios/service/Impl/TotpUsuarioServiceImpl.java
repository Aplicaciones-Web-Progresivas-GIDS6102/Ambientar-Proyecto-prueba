package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.dto.TotpConfiguracionResponseDTO;
import com.proyecto.servicios.entity.Usuario;
import com.proyecto.servicios.exception.SegundoFactorInvalidoException;
import com.proyecto.servicios.exception.UsuarioNoEncontradoException;
import com.proyecto.servicios.exception.ValidacionNegocioException;
import com.proyecto.servicios.repositorys.UsuarioRepository;
import com.proyecto.servicios.service.AesCipherService;
import com.proyecto.servicios.service.TotpService;
import com.proyecto.servicios.service.TotpUsuarioService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Base64;

@Service
@RequiredArgsConstructor
@Slf4j
public class TotpUsuarioServiceImpl implements TotpUsuarioService {

    private static final String CODIGO_INVALIDO = "El código de Google Authenticator es inválido o ya fue utilizado.";

    private final UsuarioRepository usuarioRepository;
    private final TotpService totpService;
    private final AesCipherService aesCipherService;

    @Value("${totp.emisor:Banco GestoPago}")
    private String emisor;

    @Override
    @Transactional
    public TotpConfiguracionResponseDTO configurar(String username) {
        Usuario usuario = buscar(username);
        if (Boolean.TRUE.equals(usuario.getTotpHabilitado())) {
            throw new ValidacionNegocioException(
                    "Google Authenticator ya está activo. Desactívelo antes de vincular un nuevo dispositivo.");
        }
        String secreto = totpService.generarSecreto();
        usuario.setTotpSecret(aesCipherService.cifrar(secreto));
        usuario.setTotpUltimoPaso(null);
        usuarioRepository.save(usuario);
        log.info("Secreto TOTP generado (pendiente de confirmar) para usuario: {}", username);

        String cuenta = cuentaVisible(usuario);
        String uri = totpService.construirUriOtpauth(cuenta, secreto);
        String qr = "data:image/png;base64," + Base64.getEncoder().encodeToString(totpService.generarQrPng(uri));
        return TotpConfiguracionResponseDTO.builder()
                .secreto(secreto)
                .otpauthUri(uri)
                .qrBase64(qr)
                .emisor(emisor)
                .cuenta(cuenta)
                .habilitado(false)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] obtenerQrPendiente(String username) {
        Usuario usuario = buscar(username);
        if (Boolean.TRUE.equals(usuario.getTotpHabilitado()) || usuario.getTotpSecret() == null) {
            throw new ValidacionNegocioException(
                    "No hay una vinculación pendiente. Llame primero a /api/v1/usuarios/totp/configurar.");
        }
        String secreto = aesCipherService.descifrar(usuario.getTotpSecret());
        return totpService.generarQrPng(totpService.construirUriOtpauth(cuentaVisible(usuario), secreto));
    }

    @Override
    @Transactional
    public void activar(String username, String codigo) {
        Usuario usuario = buscar(username);
        if (Boolean.TRUE.equals(usuario.getTotpHabilitado())) {
            throw new ValidacionNegocioException("Google Authenticator ya está activo.");
        }
        if (usuario.getTotpSecret() == null) {
            throw new ValidacionNegocioException(
                    "No hay una vinculación pendiente. Llame primero a /api/v1/usuarios/totp/configurar.");
        }
        if (!aceptarCodigo(usuario, codigo)) {
            throw new SegundoFactorInvalidoException(CODIGO_INVALIDO);
        }
        usuario.setTotpHabilitado(true);
        usuarioRepository.save(usuario);
        log.info("Google Authenticator activado para usuario: {}", username);
    }

    @Override
    @Transactional
    public void desactivar(String username, String codigo) {
        Usuario usuario = buscar(username);
        if (!Boolean.TRUE.equals(usuario.getTotpHabilitado())) {
            throw new ValidacionNegocioException("Google Authenticator no está activo.");
        }
        if (!Boolean.TRUE.equals(usuario.getCorreo2faHabilitado())) {
            throw new ValidacionNegocioException("Debes mantener al menos un método de verificación en dos pasos. "
                    + "Activa la verificación por correo antes de desactivar Google Authenticator.");
        }
        if (!aceptarCodigo(usuario, codigo)) {
            throw new SegundoFactorInvalidoException(CODIGO_INVALIDO);
        }
        usuario.setTotpHabilitado(false);
        usuario.setTotpSecret(null);
        usuario.setTotpUltimoPaso(null);
        usuarioRepository.save(usuario);
        log.info("Google Authenticator desactivado para usuario: {}", username);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean estaHabilitado(String username) {
        return Boolean.TRUE.equals(buscar(username).getTotpHabilitado());
    }

    @Override
    public boolean validarCodigoLogin(Usuario usuario, String codigo) {
        return Boolean.TRUE.equals(usuario.getTotpHabilitado()) && aceptarCodigo(usuario, codigo);
    }

    @Override
    public boolean confirmarVinculacion(Usuario usuario, String codigo) {
        if (Boolean.TRUE.equals(usuario.getTotpHabilitado()) || usuario.getTotpSecret() == null) {
            return false;
        }
        if (!aceptarCodigo(usuario, codigo)) {
            return false;
        }
        usuario.setTotpHabilitado(true);
        log.info("Google Authenticator activado para usuario: {}", usuario.getUsername());
        return true;
    }

    private boolean aceptarCodigo(Usuario usuario, String codigo) {
        if (usuario.getTotpSecret() == null) {
            return false;
        }
        String secreto = aesCipherService.descifrar(usuario.getTotpSecret());
        long paso = totpService.verificarCodigo(secreto, codigo, usuario.getTotpUltimoPaso());
        if (paso < 0) {
            return false;
        }
        usuario.setTotpUltimoPaso(paso);
        return true;
    }

    private Usuario buscar(String username) {
        return usuarioRepository.findByUsername(username)
                .orElseThrow(() -> new UsuarioNoEncontradoException("Usuario no encontrado."));
    }

    private String cuentaVisible(Usuario usuario) {
        if (usuario.getCliente() != null && usuario.getCliente().getCorreo() != null) {
            return usuario.getCliente().getCorreo();
        }
        return usuario.getUsername();
    }
}

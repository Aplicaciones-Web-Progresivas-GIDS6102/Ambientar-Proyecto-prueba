package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.dto.*;
import com.proyecto.servicios.dto.catalogo.CodigoPostalResponseDTO;
import com.proyecto.servicios.entity.Cliente;
import com.proyecto.servicios.entity.Cuenta;
import com.proyecto.servicios.entity.catalogo.CatalogoProfesion;
import com.proyecto.servicios.entity.catalogo.RangoSalarial;
import com.proyecto.servicios.exception.UsuarioYaExisteException;
import com.proyecto.servicios.exception.ValidacionNegocioException;
import com.proyecto.servicios.repositorys.UsuarioRepository;
import com.proyecto.servicios.service.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Registro integral de clientes en un único envío y una única transacción.
 * Orden: validaciones (credenciales, datos personales, CURP/RFC, información laboral, domicilio) y después
 * persistencia (cliente + domicilio + información laboral + cuenta + saldo, y usuario con BCrypt).
 * Cualquier excepción revierte todo, por lo que no quedan registros incompletos.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RegistroClienteServiceImpl implements RegistroClienteService {

    private final ClienteService clienteService;
    private final AuthService authService;
    private final CatalogoService catalogoService;
    private final ClaveIdentidadService claveIdentidadService;
    private final UsuarioRepository usuarioRepository;

    @Override
    @Transactional
    public RegistroClienteResponseDTO registrar(RegistroClienteRequestDTO request) {
        ClienteRequestDTO cliente = request.getCliente();
        RegistroClienteRequestDTO.CredencialesDTO credenciales = request.getCredenciales();
        if (cliente == null || credenciales == null) {
            throw new ValidacionNegocioException("Los datos del cliente y las credenciales son obligatorios.");
        }

        String username = credenciales.getUsername() == null ? "" : credenciales.getUsername().trim();
        validarCredenciales(credenciales, username);
        validarDatosPersonales(cliente);
        claveIdentidadService.validarCoherencia(cliente.getCurp(), cliente.getRfc(), aDatosClave(cliente));
        validarInformacionLaboral(cliente);
        validarDomicilio(cliente.getDomicilio());

        Cliente clienteGuardado = clienteService.crearClienteEntidad(cliente);
        UsuarioResponseDTO usuario = authService.crearUsuarioParaCliente(clienteGuardado, username, credenciales.getPassword());

        Cuenta cuenta = clienteGuardado.getCuentas().isEmpty() ? null : clienteGuardado.getCuentas().get(0);
        log.info("Registro integral completado: clienteId={}, usuarioId={}", clienteGuardado.getId(), usuario.getId());

        return RegistroClienteResponseDTO.builder()
                .clienteId(clienteGuardado.getId())
                .usuarioId(usuario.getId())
                .username(usuario.getUsername())
                .numeroCuenta(cuenta != null ? cuenta.getNumeroCuenta() : null)
                .saldoInicial(cuenta != null && cuenta.getSaldo() != null ? cuenta.getSaldo().getSaldoDisponible() : null)
                .moneda(cuenta != null && cuenta.getSaldo() != null ? cuenta.getSaldo().getMoneda() : null)
                .curp(clienteGuardado.getCurp())
                .rfc(clienteGuardado.getRfc())
                .origenClaves(ClavesIdentidadResponseDTO.ORIGEN_CALCULADA)
                .clavesValidadasOficialmente(false)
                .mensaje("Registro completado. Ya puede iniciar sesión con su correo y contraseña.")
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean correoDisponible(String correo) {
        return !clienteService.correoRegistrado(correo);
    }

    private void validarCredenciales(RegistroClienteRequestDTO.CredencialesDTO credenciales, String username) {
        if (credenciales.getPassword() == null || !credenciales.getPassword().equals(credenciales.getConfirmacionPassword())) {
            throw new ValidacionNegocioException("La confirmación de la contraseña no coincide.");
        }
        if (usuarioRepository.existsByUsername(username)) {
            throw new UsuarioYaExisteException("El nombre de usuario '" + username + "' ya está registrado.");
        }
    }

    private static void validarDatosPersonales(ClienteRequestDTO cliente) {
        if (cliente.getEntidadNacimiento() == null || cliente.getEntidadNacimiento().isBlank()) {
            throw new ValidacionNegocioException("La entidad de nacimiento es obligatoria.");
        }
        String telefono = cliente.getTelefonoMovilFinal();
        if (telefono == null || !telefono.matches("^\\d{10}$")) {
            throw new ValidacionNegocioException("El teléfono móvil es obligatorio y debe contener exactamente 10 dígitos.");
        }
        cliente.setTelefonoMovil(telefono);
        cliente.setCurp(mayusculas(cliente.getCurp()));
        cliente.setRfc(mayusculas(cliente.getRfc()));
        cliente.setEntidadNacimiento(mayusculas(cliente.getEntidadNacimiento()));
    }

    private void validarInformacionLaboral(ClienteRequestDTO cliente) {
        InformacionLaboralDTO laboral = cliente.getInformacionLaboral();
        if (laboral == null) {
            throw new ValidacionNegocioException("La información laboral y financiera es obligatoria.");
        }
        CatalogoProfesion profesion = catalogoService.obtenerProfesion(laboral.getProfesionClave());
        RangoSalarial rango = catalogoService.obtenerRangoSalarial(laboral.getRangoSalarialClave());
        if (!rango.contiene(laboral.getIngresoMensual())) {
            throw new ValidacionNegocioException(
                    "El ingreso mensual no corresponde al rango salarial seleccionado (" + rango.getDescripcion() + ").");
        }
        // La ocupación se toma siempre del catálogo para evitar textos libres inconsistentes.
        laboral.setOcupacion(profesion.getNombre());
        laboral.setProfesionClave(profesion.getClave());
        laboral.setRangoSalarialClave(rango.getClave());
    }

    private void validarDomicilio(DomicilioDTO domicilio) {
        if (domicilio == null) {
            throw new ValidacionNegocioException("Los datos del domicilio son obligatorios.");
        }
        if (!catalogoService.catalogoCodigosPostalesCargado()) {
            // Sin catálogo SEPOMEX: el estado y el municipio se eligen de los catálogos de entidades y municipios.
            log.warn("Catálogo SEPOMEX no cargado: se valida estado/municipio con el catálogo de municipios (CP {}).",
                    domicilio.getCodigoPostal());
            catalogoService.validarEstadoMunicipio(domicilio.getEstado(), domicilio.getMunicipio());
            return;
        }
        // Lanza CodigoPostalNoEncontradoException si el CP no existe.
        CodigoPostalResponseDTO cp = catalogoService.consultarCodigoPostal(domicilio.getCodigoPostal());
        if (!iguales(cp.getEstado(), domicilio.getEstado()) || !iguales(cp.getMunicipio(), domicilio.getMunicipio())) {
            throw new ValidacionNegocioException("El estado y el municipio no corresponden al código postal " + cp.getCodigoPostal() + ".");
        }
        boolean coloniaValida = cp.getColonias().stream().anyMatch(c -> iguales(c.getNombre(), domicilio.getColonia()));
        if (!coloniaValida) {
            throw new ValidacionNegocioException("La colonia seleccionada no pertenece al código postal " + cp.getCodigoPostal() + ".");
        }
    }

    private static ClavesIdentidadRequestDTO aDatosClave(ClienteRequestDTO cliente) {
        return ClavesIdentidadRequestDTO.builder()
                .nombre(cliente.getNombre())
                .segundoNombre(cliente.getSegundoNombre())
                .apellidoPaterno(cliente.getApellidoPaterno())
                .apellidoMaterno(cliente.getApellidoMaterno())
                .fechaNacimiento(cliente.getFechaNacimiento())
                .sexo(cliente.getSexo())
                .entidadNacimiento(cliente.getEntidadNacimiento())
                .build();
    }

    /** Compara sin distinguir mayúsculas, acentos ni espacios repetidos (conserva dígitos y signos). */
    static boolean iguales(String a, String b) {
        return paraComparar(a).equals(paraComparar(b));
    }

    private static String paraComparar(String valor) {
        if (valor == null) {
            return "";
        }
        String sinAcentos = java.text.Normalizer.normalize(valor.trim().toUpperCase(Locale.ROOT), java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return sinAcentos.replaceAll("\\s+", " ");
    }

    private static String mayusculas(String valor) {
        return valor == null ? null : valor.trim().toUpperCase(Locale.ROOT);
    }
}

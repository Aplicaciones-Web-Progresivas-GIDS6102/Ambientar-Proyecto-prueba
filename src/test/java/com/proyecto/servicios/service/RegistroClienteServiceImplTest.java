package com.proyecto.servicios.service;

import com.proyecto.servicios.dto.*;
import com.proyecto.servicios.dto.catalogo.CodigoPostalResponseDTO;
import com.proyecto.servicios.entity.Cliente;
import com.proyecto.servicios.entity.Cuenta;
import com.proyecto.servicios.entity.Saldo;
import com.proyecto.servicios.entity.catalogo.CatalogoProfesion;
import com.proyecto.servicios.entity.catalogo.RangoSalarial;
import com.proyecto.servicios.exception.CodigoPostalNoEncontradoException;
import com.proyecto.servicios.exception.CurpDuplicadaException;
import com.proyecto.servicios.exception.UsuarioYaExisteException;
import com.proyecto.servicios.exception.ValidacionNegocioException;
import com.proyecto.servicios.repositorys.UsuarioRepository;
import com.proyecto.servicios.service.Impl.ClaveIdentidadServiceImpl;
import com.proyecto.servicios.service.Impl.RegistroClienteServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RegistroClienteServiceImplTest {

    @Mock private ClienteService clienteService;
    @Mock private AuthService authService;
    @Mock private CatalogoService catalogoService;
    @Mock private UsuarioRepository usuarioRepository;

    private final ClaveIdentidadServiceImpl claveIdentidadService = new ClaveIdentidadServiceImpl();
    private RegistroClienteServiceImpl service;
    private ClienteRequestDTO cliente;

    @BeforeEach
    void setUp() {
        service = new RegistroClienteServiceImpl(clienteService, authService, catalogoService, claveIdentidadService, usuarioRepository);

        cliente = ClienteRequestDTO.builder()
                .nombre("Juan").apellidoPaterno("Pérez").apellidoMaterno("López")
                .fechaNacimiento(LocalDate.of(1990, 5, 15)).sexo("M").entidadNacimiento("df")
                .correo("juan.perez@correo.com").telefonoMovil("5512345678")
                .domicilio(DomicilioDTO.builder().calle("Avenida Insurgentes").numeroExterior("123")
                        .colonia("del valle centro").municipio("Benito Juarez").estado("Ciudad de Mexico")
                        .codigoPostal("03100").build())
                .informacionLaboral(InformacionLaboralDTO.builder().empresa("ACME").profesionClave("22")
                        .rangoSalarialClave("RS02").ingresoMensual(new BigDecimal("15000.00")).build())
                .build();
        ClavesIdentidadRequestDTO datos = ClavesIdentidadRequestDTO.builder().nombre("Juan").apellidoPaterno("Pérez")
                .apellidoMaterno("López").fechaNacimiento(LocalDate.of(1990, 5, 15)).sexo("M").entidadNacimiento("DF").build();
        cliente.setCurp(claveIdentidadService.calcularCurp(datos).toLowerCase());
        cliente.setRfc(claveIdentidadService.calcularRfc(datos));

        when(catalogoService.obtenerProfesion("22")).thenReturn(CatalogoProfesion.builder().clave("22")
                .nombre("Investigadores y profesionistas en ciencias exactas, biológicas, ingeniería, informática y en telecomunicaciones").build());
        when(catalogoService.obtenerRangoSalarial("RS02")).thenReturn(RangoSalarial.builder().clave("RS02")
                .descripcion("De $10,000.01 a $20,000.00 MXN")
                .montoMinimo(new BigDecimal("10000.01")).montoMaximo(new BigDecimal("20000.00")).build());
        when(catalogoService.catalogoCodigosPostalesCargado()).thenReturn(true);
        when(catalogoService.consultarCodigoPostal("03100")).thenReturn(CodigoPostalResponseDTO.builder()
                .codigoPostal("03100").estado("Ciudad de México").municipio("Benito Juárez")
                .colonias(List.of(CodigoPostalResponseDTO.ColoniaDTO.builder().nombre("Del Valle Centro").build()))
                .build());
        when(usuarioRepository.existsByUsername(anyString())).thenReturn(false);

        Cliente guardado = Cliente.builder().id(7L).curp(cliente.getCurp().toUpperCase()).rfc(cliente.getRfc()).cuentas(new ArrayList<>()).build();
        Cuenta cuenta = Cuenta.builder().id(70L).numeroCuenta("4000555555").cliente(guardado).build();
        cuenta.setSaldo(Saldo.builder().cuenta(cuenta).saldoDisponible(new BigDecimal("1000.00")).saldoContable(new BigDecimal("1000.00")).build());
        guardado.getCuentas().add(cuenta);
        when(clienteService.crearClienteEntidad(any())).thenReturn(guardado);
        when(authService.crearUsuarioParaCliente(eq(guardado), eq("juanp"), eq("Mx#9vLq2Tz")))
                .thenReturn(UsuarioResponseDTO.builder().id(9L).clienteId(7L).username("juanp").activo(true).build());
    }

    private RegistroClienteRequestDTO request(String password, String confirmacion) {
        return RegistroClienteRequestDTO.builder().cliente(cliente)
                .credenciales(RegistroClienteRequestDTO.CredencialesDTO.builder()
                        .username(" juanp ").password(password).confirmacionPassword(confirmacion).build())
                .build();
    }

    @Test
    @DisplayName("Alta completa en un solo envío: cliente, cuenta, saldo inicial y usuario")
    void registroCompleto() {
        RegistroClienteResponseDTO r = service.registrar(request("Mx#9vLq2Tz", "Mx#9vLq2Tz"));

        assertThat(r.getClienteId()).isEqualTo(7L);
        assertThat(r.getUsuarioId()).isEqualTo(9L);
        assertThat(r.getUsername()).isEqualTo("juanp");
        assertThat(r.getNumeroCuenta()).isEqualTo("4000555555");
        assertThat(r.getSaldoInicial()).isEqualByComparingTo("1000.00");
        assertThat(r.getMoneda()).isEqualTo("MXN");
        assertThat(r.isClavesValidadasOficialmente()).isFalse();
        assertThat(r.getOrigenClaves()).isEqualTo(ClavesIdentidadResponseDTO.ORIGEN_CALCULADA);

        // Normalizaciones aplicadas antes de persistir
        assertThat(cliente.getCurp()).isEqualTo(cliente.getCurp().toUpperCase());
        assertThat(cliente.getEntidadNacimiento()).isEqualTo("DF");
        assertThat(cliente.getInformacionLaboral().getOcupacion()).startsWith("Investigadores y profesionistas");

        InOrder orden = inOrder(clienteService, authService);
        orden.verify(clienteService).crearClienteEntidad(cliente);
        orden.verify(authService).crearUsuarioParaCliente(any(), eq("juanp"), eq("Mx#9vLq2Tz"));
    }

    @Test
    @DisplayName("Sin catálogo SEPOMEX: el estado y el municipio se validan con el catálogo de municipios")
    void sinCatalogoSepomex() {
        when(catalogoService.catalogoCodigosPostalesCargado()).thenReturn(false);
        service.registrar(request("Mx#9vLq2Tz", "Mx#9vLq2Tz"));
        verify(catalogoService, never()).consultarCodigoPostal(anyString());
        verify(catalogoService).validarEstadoMunicipio(anyString(), anyString());
        verify(clienteService).crearClienteEntidad(any());
    }

    @Test
    @DisplayName("Sin catálogo SEPOMEX: un municipio de otro estado se rechaza y no se crea nada")
    void sinCatalogoSepomexMunicipioDeOtroEstado() {
        when(catalogoService.catalogoCodigosPostalesCargado()).thenReturn(false);
        doThrow(new ValidacionNegocioException("El municipio seleccionado no pertenece al estado de Ciudad de México."))
                .when(catalogoService).validarEstadoMunicipio(anyString(), anyString());
        assertThatThrownBy(() -> service.registrar(request("Mx#9vLq2Tz", "Mx#9vLq2Tz")))
                .isInstanceOf(ValidacionNegocioException.class).hasMessageContaining("no pertenece");
        verify(clienteService, never()).crearClienteEntidad(any());
    }

    @Test
    @DisplayName("Confirmación de contraseña distinta: no se crea nada")
    void passwordNoCoincide() {
        assertThatThrownBy(() -> service.registrar(request("Mx#9vLq2Tz", "Mx#9vLq2Tw")))
                .isInstanceOf(ValidacionNegocioException.class)
                .hasMessageContaining("confirmación");
        verifyNoInteractions(clienteService, authService);
    }

    @Test
    @DisplayName("Username duplicado: 409 antes de crear el cliente")
    void usernameDuplicado() {
        when(usuarioRepository.existsByUsername("juanp")).thenReturn(true);
        assertThatThrownBy(() -> service.registrar(request("Mx#9vLq2Tz", "Mx#9vLq2Tz"))).isInstanceOf(UsuarioYaExisteException.class);
        verifyNoInteractions(clienteService, authService);
    }

    @Test
    @DisplayName("CURP que no corresponde a los datos personales es rechazada")
    void curpIncoherente() {
        cliente.setNombre("Pedro");
        assertThatThrownBy(() -> service.registrar(request("Mx#9vLq2Tz", "Mx#9vLq2Tz")))
                .isInstanceOf(ValidacionNegocioException.class)
                .hasMessageContaining("CURP no corresponde");
        verifyNoInteractions(clienteService, authService);
    }

    @Test
    @DisplayName("Ingreso mensual fuera del rango salarial seleccionado")
    void ingresoFueraDeRango() {
        cliente.getInformacionLaboral().setIngresoMensual(new BigDecimal("25000.00"));
        assertThatThrownBy(() -> service.registrar(request("Mx#9vLq2Tz", "Mx#9vLq2Tz")))
                .hasMessageContaining("no corresponde al rango salarial");
        verifyNoInteractions(clienteService);
    }

    @Test
    @DisplayName("Colonia, estado o municipio que no pertenecen al CP")
    void domicilioIncoherente() {
        cliente.getDomicilio().setColonia("Narvarte");
        assertThatThrownBy(() -> service.registrar(request("Mx#9vLq2Tz", "Mx#9vLq2Tz")))
                .hasMessageContaining("colonia seleccionada no pertenece");

        cliente.getDomicilio().setColonia("Del Valle Centro");
        cliente.getDomicilio().setMunicipio("Coyoacán");
        assertThatThrownBy(() -> service.registrar(request("Mx#9vLq2Tz", "Mx#9vLq2Tz")))
                .hasMessageContaining("no corresponden al código postal");
        verifyNoInteractions(clienteService);
    }

    @Test
    @DisplayName("CP inexistente en SEPOMEX")
    void cpInexistente() {
        when(catalogoService.consultarCodigoPostal("03100")).thenThrow(new CodigoPostalNoEncontradoException("no existe"));
        assertThatThrownBy(() -> service.registrar(request("Mx#9vLq2Tz", "Mx#9vLq2Tz"))).isInstanceOf(CodigoPostalNoEncontradoException.class);
        verifyNoInteractions(clienteService);
    }

    @Test
    @DisplayName("Datos obligatorios del registro integral: entidad, teléfono, información laboral, domicilio")
    void datosObligatorios() {
        cliente.setEntidadNacimiento(" ");
        assertThatThrownBy(() -> service.registrar(request("Mx#9vLq2Tz", "Mx#9vLq2Tz"))).hasMessageContaining("entidad de nacimiento");

        cliente.setEntidadNacimiento("DF");
        cliente.setTelefonoMovil("");
        assertThatThrownBy(() -> service.registrar(request("Mx#9vLq2Tz", "Mx#9vLq2Tz"))).hasMessageContaining("teléfono móvil");

        cliente.setTelefonoMovil("5512345678");
        InformacionLaboralDTO laboral = cliente.getInformacionLaboral();
        cliente.setInformacionLaboral(null);
        assertThatThrownBy(() -> service.registrar(request("Mx#9vLq2Tz", "Mx#9vLq2Tz"))).hasMessageContaining("información laboral");

        cliente.setInformacionLaboral(laboral);
        cliente.setDomicilio(null);
        assertThatThrownBy(() -> service.registrar(request("Mx#9vLq2Tz", "Mx#9vLq2Tz"))).hasMessageContaining("domicilio");

        assertThatThrownBy(() -> service.registrar(RegistroClienteRequestDTO.builder().build()))
                .hasMessageContaining("obligatorios");
        verifyNoInteractions(clienteService);
    }

    @Test
    @DisplayName("Si falla una parte (p. ej. CURP duplicada al persistir) la excepción se propaga y no se crea el usuario")
    void fallaPersistenciaNoCreaUsuario() {
        when(clienteService.crearClienteEntidad(any())).thenThrow(new CurpDuplicadaException("duplicada"));
        assertThatThrownBy(() -> service.registrar(request("Mx#9vLq2Tz", "Mx#9vLq2Tz"))).isInstanceOf(CurpDuplicadaException.class);
        verifyNoInteractions(authService);
    }

    @Test
    @DisplayName("Disponibilidad del correo: reutiliza la verificación del alta de clientes")
    void correoDisponible() {
        when(clienteService.correoRegistrado("ana@correo.com")).thenReturn(true);
        when(clienteService.correoRegistrado("nuevo@correo.com")).thenReturn(false);
        assertThat(service.correoDisponible("ana@correo.com")).isFalse();
        assertThat(service.correoDisponible("nuevo@correo.com")).isTrue();
    }
}

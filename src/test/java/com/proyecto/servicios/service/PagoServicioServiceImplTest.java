package com.proyecto.servicios.service;

import com.proyecto.servicios.entity.Cliente;
import com.proyecto.servicios.entity.Cuenta;
import com.proyecto.servicios.entity.EstatusCuenta;
import com.proyecto.servicios.entity.Saldo;
import com.proyecto.servicios.entity.Usuario;
import com.proyecto.servicios.entity.gestopago.GestoPagoProducto;
import com.proyecto.servicios.enums.EstadoPagoServicio;
import com.proyecto.servicios.exception.*;
import com.proyecto.servicios.model.gestopago.PagoServicioRequest;
import com.proyecto.servicios.model.gestopago.PagoServicioResponse;
import com.proyecto.servicios.model.gestopago.PagoServicioValidado;
import com.proyecto.servicios.repositorys.CuentaRepository;
import com.proyecto.servicios.repositorys.UsuarioRepository;
import com.proyecto.servicios.repositorys.gestopago.GestoPagoProductoRepository;
import com.proyecto.servicios.service.Impl.PagoServicioServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PagoServicioServiceImplTest {

    private static final String USERNAME = "usuario1";
    private static final String CUENTA = "4000123456";

    @Mock private CuentaRepository cuentaRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private GestoPagoProductoRepository productoRepository;
    @Mock private ObjectProvider<SegundoFactorService> segundoFactorProvider;
    @Mock private ObjectProvider<SentTxGateway> gatewayProvider;
    @Mock private SegundoFactorService segundoFactor;
    @Mock private SentTxGateway gateway;

    private PagoServicioServiceImpl service;
    private Cliente cliente;
    private Cuenta cuenta;
    private Usuario usuario;
    private GestoPagoProducto producto;

    @BeforeEach
    void setUp() {
        service = new PagoServicioServiceImpl(cuentaRepository, usuarioRepository, productoRepository,
                segundoFactorProvider, gatewayProvider);

        cliente = new Cliente();
        cliente.setId(10L);
        cliente.setActivo(true);

        cuenta = Cuenta.builder().id(1L).numeroCuenta(CUENTA).cliente(cliente)
                .estatusCuenta(EstatusCuenta.builder().nombre("ACTIVA").activo(true).build())
                .build();
        cuenta.setSaldo(Saldo.builder().cuenta(cuenta).saldoDisponible(new BigDecimal("500.00")).build());

        usuario = Usuario.builder().username(USERNAME).cliente(cliente).activo(true).bloqueado(false).build();

        producto = GestoPagoProducto.builder().idServicio("2284").idProducto("14302").precio(100.0)
                .servicio("ABIB").producto("ABIB 100")
                .legend("Recibe soporte las 24h del dia marcando desde tu telefono al *787. Conserva tu comprobante de pago.")
                .build();

        when(cuentaRepository.findByNumeroCuenta(CUENTA)).thenReturn(Optional.of(cuenta));
        when(usuarioRepository.findByUsername(USERNAME)).thenReturn(Optional.of(usuario));
        when(productoRepository.findFirstByIdServicioAndIdProducto("2284", "14302")).thenReturn(Optional.of(producto));
        when(segundoFactorProvider.getIfAvailable()).thenReturn(segundoFactor);
        when(gatewayProvider.getIfAvailable()).thenReturn(gateway);
        when(segundoFactor.validarYConsumir(anyLong(), anyString())).thenReturn(true);
        when(segundoFactor.validarYConsumir(anyLong(), any(), any(), any(), any(), anyString())).thenReturn(true);
        when(gateway.enviar(any())).thenReturn(PagoServicioResponse.builder()
                .estado(EstadoPagoServicio.APLICADO).upc("UPC1").build());
    }

    private PagoServicioRequest request() {
        return PagoServicioRequest.builder().numCuenta(CUENTA).idServicio("2284").idProducto("14302")
                .monto(new BigDecimal("100.00")).telefono("5512345678").codigo2FA("907531").build();
    }

    @Test
    void pagoValido_validaTodoYEnviaAlProveedorSinCodigo2FA() {
        PagoServicioResponse r = service.pagarServicio(request(), USERNAME);

        assertThat(r.getEstado()).isEqualTo(EstadoPagoServicio.APLICADO);
        ArgumentCaptor<PagoServicioValidado> captor = ArgumentCaptor.forClass(PagoServicioValidado.class);
        verify(gateway).enviar(captor.capture());
        assertThat(captor.getValue().monto()).isEqualByComparingTo("100.00");
        assertThat(captor.getValue().toString()).doesNotContain("907531");
        // El 2FA se valida antes de llamar al proveedor
        var orden = inOrder(segundoFactor, gateway);
        orden.verify(segundoFactor).validarYConsumir(eq(10L), eq(1L), eq("2284"), eq("14302"), eq(new BigDecimal("100.00")), eq("907531"));
        orden.verify(gateway).enviar(any());
    }

    @Test
    void pagoValido_descuentaSaldo() {
        service.pagarServicio(request(), USERNAME);
        // Saldo inicial 500.00 - 100.00 = 400.00
        assertThat(cuenta.getSaldo().getSaldoDisponible()).isEqualByComparingTo("400.00");
    }

    @Test
    void pagoPendiente_noModificaSaldo() {
        when(gateway.enviar(any())).thenReturn(PagoServicioResponse.builder()
                .estado(EstadoPagoServicio.PENDIENTE_CONFIRMACION).upc("UPC1").build());
        service.pagarServicio(request(), USERNAME);
        assertThat(cuenta.getSaldo().getSaldoDisponible()).isEqualByComparingTo("500.00");
    }

    @Test
    void pagoRechazado_noModificaSaldo() {
        when(gateway.enviar(any())).thenReturn(PagoServicioResponse.builder()
                .estado(EstadoPagoServicio.RECHAZADO).upc("UPC1").build());
        service.pagarServicio(request(), USERNAME);
        assertThat(cuenta.getSaldo().getSaldoDisponible()).isEqualByComparingTo("500.00");
    }

    @Test
    void pagoRechazadoCodigo01_generaComprobanteDePagoNoValidoSinCargo() {
        java.time.LocalDateTime fecha = java.time.LocalDateTime.of(2026, 11, 29, 10, 30);
        when(gateway.enviar(any())).thenReturn(PagoServicioResponse.builder()
                .estado(EstadoPagoServicio.RECHAZADO).upc("UPC-SISTEMA-01")
                .idServicio("2284").idProducto("14302").monto(new BigDecimal("100.00"))
                .codigoProveedor("01").mensaje("Operacion no valida").fechaOperacion(fecha).build());

        PagoServicioResponse r = service.pagarServicio(request(), USERNAME);

        assertThat(r.getEstado()).isEqualTo(EstadoPagoServicio.RECHAZADO);
        assertThat(cuenta.getSaldo().getSaldoDisponible()).isEqualByComparingTo("500.00");
        var comprobante = r.getComprobante();
        assertThat(comprobante).isNotNull();
        assertThat(comprobante.getTipo()).isEqualTo("PAGO_NO_VALIDO");
        assertThat(comprobante.getUpc()).isEqualTo("UPC-SISTEMA-01");
        assertThat(comprobante.getFechaHora()).isEqualTo(fecha);
        assertThat(comprobante.getResultado()).isEqualTo("RECHAZADO");
        assertThat(comprobante.getCodigoProveedor()).isEqualTo("01");
        assertThat(comprobante.getMensajeProveedor()).isEqualTo("Operacion no valida");
        assertThat(comprobante.getNumAutorizacion()).isNull();
        assertThat(comprobante.getLeyenda()).contains("PAGO NO VÁLIDO");
        assertThat(comprobante.getMoneda()).isEqualTo("MXN");
        assertThat(comprobante.getProducto()).isEqualTo("ABIB — ABIB 100");
        assertThat(comprobante.getLeyendaProducto()).startsWith("Recibe soporte las 24h");
    }

    @Test
    void pagoRechazado_sinLeyendaEnCatalogo_noInventaLeyenda() {
        producto.setLegend("  ");
        when(gateway.enviar(any())).thenReturn(PagoServicioResponse.builder()
                .estado(EstadoPagoServicio.RECHAZADO).upc("UPC3").codigoProveedor("01").build());

        PagoServicioResponse r = service.pagarServicio(request(), USERNAME);

        assertThat(r.getComprobante().getLeyendaProducto()).isNull();
    }

    @Test
    void pagoRechazado_conservaAutorizacionEnviadaPorGestoPago() {
        when(gateway.enviar(any())).thenReturn(PagoServicioResponse.builder()
                .estado(EstadoPagoServicio.RECHAZADO).upc("UPC2").codigoProveedor("01").numAutorizacion("554433").build());

        PagoServicioResponse r = service.pagarServicio(request(), USERNAME);

        assertThat(r.getComprobante().getNumAutorizacion()).isEqualTo("554433");
        assertThat(r.getComprobante().getFechaHora()).isNotNull();
    }

    @Test
    void pagoAplicado_noGeneraComprobanteDePagoNoValido() {
        PagoServicioResponse r = service.pagarServicio(request(), USERNAME);
        assertThat(r.getComprobante()).isNull();
    }

    @Test
    void cuentaInexistente() {
        when(cuentaRepository.findByNumeroCuenta(CUENTA)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.pagarServicio(request(), USERNAME)).isInstanceOf(CuentaNoEncontradaException.class);
        verifyNoInteractions(gateway, segundoFactor);
    }

    @Test
    void cuentaAjena() {
        Cliente otro = new Cliente();
        otro.setId(99L);
        usuario.setCliente(otro);
        assertThatThrownBy(() -> service.pagarServicio(request(), USERNAME)).isInstanceOf(CuentaNoAutorizadaException.class);
        verifyNoInteractions(gateway, segundoFactor);
    }

    @Test
    void usuarioDesconocido() {
        when(usuarioRepository.findByUsername(anyString())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.pagarServicio(request(), "otro")).isInstanceOf(CuentaNoAutorizadaException.class);
        verifyNoInteractions(gateway);
    }

    @Test
    void usuarioBloqueado() {
        usuario.setBloqueado(true);
        assertThatThrownBy(() -> service.pagarServicio(request(), USERNAME)).isInstanceOf(CuentaNoAutorizadaException.class);
        verifyNoInteractions(gateway);
    }

    @Test
    void clienteInactivo() {
        cliente.setActivo(false);
        assertThatThrownBy(() -> service.pagarServicio(request(), USERNAME)).isInstanceOf(CuentaNoAutorizadaException.class);
        verifyNoInteractions(gateway);
    }

    @Test
    void cuentaBloqueada() {
        cuenta.getEstatusCuenta().setNombre("BLOQUEADA");
        assertThatThrownBy(() -> service.pagarServicio(request(), USERNAME)).isInstanceOf(CuentaNoAutorizadaException.class);
        verifyNoInteractions(gateway);
    }

    @Test
    void servicioInexistente() {
        when(productoRepository.findFirstByIdServicioAndIdProducto(anyString(), anyString())).thenReturn(Optional.empty());
        when(productoRepository.existsByIdServicio("2284")).thenReturn(false);
        assertThatThrownBy(() -> service.pagarServicio(request(), USERNAME))
                .isInstanceOf(ProductoNoValidoException.class).hasMessageContaining("servicio indicado no existe");
        verifyNoInteractions(gateway);
    }

    @Test
    void productoNoCorrespondeAlServicio() {
        when(productoRepository.findFirstByIdServicioAndIdProducto(anyString(), anyString())).thenReturn(Optional.empty());
        when(productoRepository.existsByIdServicio("2284")).thenReturn(true);
        assertThatThrownBy(() -> service.pagarServicio(request(), USERNAME))
                .isInstanceOf(ProductoNoValidoException.class).hasMessageContaining("no corresponde");
        verifyNoInteractions(gateway);
    }

    @Test
    void montoDistintoAlPrecioFijo() {
        PagoServicioRequest r = request();
        r.setMonto(new BigDecimal("50.00"));
        assertThatThrownBy(() -> service.pagarServicio(r, USERNAME)).isInstanceOf(ProductoNoValidoException.class);
        verifyNoInteractions(gateway);
    }

    @Test
    void productoImporteVariable_aceptaMonto() {
        producto.setPrecio(0.0);
        PagoServicioRequest r = request();
        r.setMonto(new BigDecimal("237.50"));
        assertThat(service.pagarServicio(r, USERNAME).getEstado()).isEqualTo(EstadoPagoServicio.APLICADO);
    }

    @Test
    void saldoInsuficiente_noLlamaProveedorNi2FA() {
        cuenta.getSaldo().setSaldoDisponible(new BigDecimal("99.99"));
        assertThatThrownBy(() -> service.pagarServicio(request(), USERNAME)).isInstanceOf(SaldoInsuficienteException.class);
        verifyNoInteractions(gateway, segundoFactor);
    }

    @Test
    void codigo2FAIncorrecto() {
        when(segundoFactor.validarYConsumir(anyLong(), anyString())).thenReturn(false);
        when(segundoFactor.validarYConsumir(anyLong(), any(), any(), any(), any(), anyString())).thenReturn(false);
        assertThatThrownBy(() -> service.pagarServicio(request(), USERNAME)).isInstanceOf(SegundoFactorInvalidoException.class);
        verifyNoInteractions(gateway);
    }

    @Test
    void sin2FAImplementado_responde503SinLlamarProveedor() {
        when(segundoFactorProvider.getIfAvailable()).thenReturn(null);
        assertThatThrownBy(() -> service.pagarServicio(request(), USERNAME)).isInstanceOf(IntegracionNoDisponibleException.class);
        verifyNoInteractions(gateway);
    }

    @Test
    void sinGateway_noConsumeCodigo2FA() {
        when(gatewayProvider.getIfAvailable()).thenReturn(null);
        assertThatThrownBy(() -> service.pagarServicio(request(), USERNAME)).isInstanceOf(IntegracionNoDisponibleException.class);
        verifyNoInteractions(segundoFactor);
    }

    @Test
    void resultadoPendiente_seDevuelveSinMarcarComoAplicado() {
        when(gateway.enviar(any())).thenReturn(PagoServicioResponse.builder()
                .estado(EstadoPagoServicio.PENDIENTE_CONFIRMACION).upc("UPC1").build());
        assertThat(service.pagarServicio(request(), USERNAME).getEstado()).isEqualTo(EstadoPagoServicio.PENDIENTE_CONFIRMACION);
        verify(gateway, times(1)).enviar(any());
    }

    @Test
    void respuestaVaciaDelProveedor_noSeReintenta() {
        when(gateway.enviar(any())).thenReturn(null);
        assertThatThrownBy(() -> service.pagarServicio(request(), USERNAME)).isInstanceOf(IntegracionNoDisponibleException.class);
        verify(gateway, times(1)).enviar(any());
    }

    @Test
    void conciliarTransaccion_Exitoso() {
        when(gateway.confirmar("UPC1")).thenReturn(PagoServicioResponse.builder()
                .estado(EstadoPagoServicio.APLICADO).upc("UPC1").build());

        PagoServicioResponse resp = service.conciliarTransaccion("UPC1");
        assertThat(resp.getEstado()).isEqualTo(EstadoPagoServicio.APLICADO);
    }

    @Test
    void conciliarTransaccion_Rechazada_AdjuntaComprobanteConLeyenda() {
        when(gateway.confirmar("UPC9")).thenReturn(PagoServicioResponse.builder()
                .estado(EstadoPagoServicio.RECHAZADO).upc("UPC9").idServicio("2284").idProducto("14302")
                .mensaje("Not Applied").build());

        PagoServicioResponse resp = service.conciliarTransaccion("UPC9");

        assertThat(resp.getComprobante()).isNotNull();
        assertThat(resp.getComprobante().getLeyendaProducto()).contains("*787");
        assertThat(resp.getComprobante().getProducto()).isEqualTo("ABIB — ABIB 100");
    }

    @Test
    void conciliarTransaccion_SinGateway_LanzaExcepcion() {
        when(gatewayProvider.getIfAvailable()).thenReturn(null);
        assertThatThrownBy(() -> service.conciliarTransaccion("UPC1"))
                .isInstanceOf(IntegracionNoDisponibleException.class);
    }

    @Test
    void descontarSaldo_ArgumentosNulos() {
        assertDoesNotThrow(() -> {
            service.descontarSaldo(null, null);
            service.descontarSaldo(cuenta, null);
        });
    }

    @Test
    void descontarSaldo_SaldoInsuficiente_LanzaExcepcion() {
        cuenta.getSaldo().setSaldoDisponible(new BigDecimal("10.00"));
        assertThatThrownBy(() -> service.descontarSaldo(cuenta, new BigDecimal("100.00")))
                .isInstanceOf(SaldoInsuficienteException.class);
    }

    @Test
    void usuarioBloqueado_LanzaCuentaNoAutorizadaException() {
        usuario.setBloqueado(true);
        assertThatThrownBy(() -> service.pagarServicio(request(), USERNAME))
                .isInstanceOf(CuentaNoAutorizadaException.class);
    }

    @Test
    void clienteInactivo_LanzaCuentaNoAutorizadaException() {
        cliente.setActivo(false);
        assertThatThrownBy(() -> service.pagarServicio(request(), USERNAME))
                .isInstanceOf(CuentaNoAutorizadaException.class);
    }

    @Test
    void estatusCuentaInactivo_LanzaCuentaNoAutorizadaException() {
        cuenta.getEstatusCuenta().setActivo(false);
        assertThatThrownBy(() -> service.pagarServicio(request(), USERNAME))
                .isInstanceOf(CuentaNoAutorizadaException.class);
    }

    @Test
    void recargaTelcel_conLetras_seRechazaAntesDeConsumirElCodigoYSinTocarElProveedor() {
        producto.setTipoReferencia("a");
        PagoServicioRequest conLetras = PagoServicioRequest.builder().numCuenta(CUENTA).idServicio("2284").idProducto("14302")
                .monto(new BigDecimal("100.00")).referencia("jaisskaba").codigo2FA("907531").build();

        assertThatThrownBy(() -> service.pagarServicio(conLetras, USERNAME))
                .isInstanceOf(com.proyecto.servicios.exception.ValidacionNegocioException.class)
                .hasMessageContaining("solo admite dígitos");

        verify(segundoFactor, never()).validarYConsumir(anyLong(), any(), any(), any(), any(), anyString());
        verifyNoInteractions(gateway);
        assertThat(cuenta.getSaldo().getSaldoDisponible()).isEqualByComparingTo("500.00");
    }

    @Test
    void recargaTelcel_conTelefonoValido_sigueSuCurso() {
        producto.setTipoReferencia("a");

        assertThat(service.pagarServicio(request(), USERNAME).getEstado()).isEqualTo(EstadoPagoServicio.APLICADO);
    }

    private EmailService conCorreo() {
        EmailService email = mock(EmailService.class);
        cliente.setCorreo("ana.perez@example.com");
        cliente.setNombre("Ana");
        cliente.setApellidoPaterno("Pérez");
        service.setEmailService(email);
        return email;
    }

    private PagoServicioResponse rechazoPorOrigen() {
        return PagoServicioResponse.builder().estado(EstadoPagoServicio.RECHAZADO).upc("GP7K2M9QX4").codigoProveedor("05")
                .mensaje("Operación no exitosa: ...").fechaOperacion(java.time.LocalDateTime.of(2026, 12, 1, 10, 0))
                .validacionServicio(com.proyecto.servicios.model.gestopago.ValidacionServicioDTO.builder().numAutorizacion("-1")
                        .codigoRespuesta("05").valido(false).validacionCompletada(false).mensajeProveedor("Origen Valido")
                        .idDistribuidor("83").build())
                .build();
    }

    @Test
    void operacionNoRealizada_enviaCorreoConElDesgloseYNoDescuenta() {
        EmailService email = conCorreo();
        when(gateway.enviar(any())).thenReturn(rechazoPorOrigen());

        PagoServicioResponse r = service.pagarServicio(request(), USERNAME);

        assertThat(r.getEstado()).isEqualTo(EstadoPagoServicio.RECHAZADO);
        assertThat(cuenta.getSaldo().getSaldoDisponible()).isEqualByComparingTo("500.00"); // sin descuento
        ArgumentCaptor<PagoNoRealizadoCorreoPlantilla.Datos> captor = ArgumentCaptor.forClass(PagoNoRealizadoCorreoPlantilla.Datos.class);
        verify(email).enviarPagoNoRealizado(eq("ana.perez@example.com"), captor.capture());
        PagoNoRealizadoCorreoPlantilla.Datos d = captor.getValue();
        assertThat(d.upc()).isEqualTo("GP7K2M9QX4");
        assertThat(d.nombreCliente()).isEqualTo("Ana Pérez");
        assertThat(d.operacion()).isEqualTo("ABIB — ABIB 100");
        assertThat(d.referencia()).isEqualTo("5512345678");
        assertThat(d.motivo()).contains("La API de GestoPago no se pudo consumir").contains("código 05");
        assertThat(d.validacion().getNumAutorizacion()).isEqualTo("-1");
        assertThat(r.getCorreoExplicacionEnviado()).isTrue();
        assertThat(r.getCorreoEnmascarado()).isEqualTo("a***z@example.com");
    }

    @Test
    void operacionNoRealizada_siElCorreoFallaLoIndicaYSigueRechazada() {
        EmailService email = conCorreo();
        doThrow(new com.proyecto.servicios.exception.CorreoNoEnviadoException("sin proveedor"))
                .when(email).enviarPagoNoRealizado(anyString(), any());
        when(gateway.enviar(any())).thenReturn(rechazoPorOrigen());

        PagoServicioResponse r = service.pagarServicio(request(), USERNAME);

        assertThat(r.getEstado()).isEqualTo(EstadoPagoServicio.RECHAZADO);
        assertThat(r.getCorreoExplicacionEnviado()).isFalse(); // nunca se afirma que se envió
        assertThat(cuenta.getSaldo().getSaldoDisponible()).isEqualByComparingTo("500.00");
    }

    @Test
    void rechazoSinValidacionDeOrigen_explicaElCodigoDelProveedor() {
        EmailService email = conCorreo();
        when(gateway.enviar(any())).thenReturn(PagoServicioResponse.builder().estado(EstadoPagoServicio.RECHAZADO)
                .upc("GP1").codigoProveedor("01").mensaje("Operacion no valida").build());

        service.pagarServicio(request(), USERNAME);

        ArgumentCaptor<PagoNoRealizadoCorreoPlantilla.Datos> captor = ArgumentCaptor.forClass(PagoNoRealizadoCorreoPlantilla.Datos.class);
        verify(email).enviarPagoNoRealizado(anyString(), captor.capture());
        assertThat(captor.getValue().motivo()).isEqualTo("GestoPago rechazó la operación (código 01), por lo que el pago no se aplicó.");
        assertThat(captor.getValue().validacion()).isNull();
    }

    @Test
    void pagoAplicadoOPendiente_noEnviaCorreoDeOperacionNoRealizada() {
        EmailService email = conCorreo();

        service.pagarServicio(request(), USERNAME); // APLICADO (configuración por defecto)
        when(gateway.enviar(any())).thenReturn(PagoServicioResponse.builder().estado(EstadoPagoServicio.PENDIENTE_CONFIRMACION).upc("U2").build());
        service.pagarServicio(request(), USERNAME);

        verify(email, never()).enviarPagoNoRealizado(anyString(), any());
    }
}

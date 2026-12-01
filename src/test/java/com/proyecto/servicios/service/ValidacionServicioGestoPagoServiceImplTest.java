package com.proyecto.servicios.service;

import com.proyecto.servicios.entity.gestopago.GestoPagoTransaccion;
import com.proyecto.servicios.entity.gestopago.GestoPagoValidacionServicio;
import com.proyecto.servicios.enums.EstadoPagoServicio;
import com.proyecto.servicios.model.gestopago.ComprobantePagoDTO;
import com.proyecto.servicios.model.gestopago.GestoPagoProductXmlResponse;
import com.proyecto.servicios.model.gestopago.GestoPagoProductXmlResponse.MensajeXml;
import com.proyecto.servicios.model.gestopago.PagoServicioResponse;
import com.proyecto.servicios.model.gestopago.ValidacionServicioDTO;
import com.proyecto.servicios.repositorys.gestopago.GestoPagoTransaccionRepository;
import com.proyecto.servicios.repositorys.gestopago.GestoPagoValidacionServicioRepository;
import com.proyecto.servicios.service.Impl.ValidacionServicioGestoPagoServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ValidacionServicioGestoPagoServiceImplTest {

    /** Forma real del TEXTO de getProductList.do (IPs acortadas). */
    private static final String TEXTO_REAL = "{validationCompleted=false, codigoDispositivo=GPS83-TPV-17, "
            + "IP=52.9.155.108, isValid=false, validIPS=(83): , (83) [163.192.134.186],[44.205.98.58], 3.143.40.3, "
            + "message=Origen Valido, idDistribuidor=83}";

    private GestoPagoValidacionServicioRepository validacionRepository;
    private GestoPagoTransaccionRepository transaccionRepository;
    private ValidacionServicioGestoPagoServiceImpl servicio;

    @BeforeEach
    void setUp() {
        validacionRepository = mock(GestoPagoValidacionServicioRepository.class);
        transaccionRepository = mock(GestoPagoTransaccionRepository.class);
        when(validacionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        servicio = new ValidacionServicioGestoPagoServiceImpl(validacionRepository, transaccionRepository);
    }

    private static GestoPagoProductXmlResponse respuesta(String codigo, String texto) {
        GestoPagoProductXmlResponse r = new GestoPagoProductXmlResponse();
        r.setMensaje(new MensajeXml(codigo, texto));
        return r;
    }

    /** Forma real: NUM_AUTORIZACION en la raíz de RESPONSE, junto a MENSAJE (no dentro del TEXTO). */
    private static GestoPagoProductXmlResponse respuestaReal() {
        GestoPagoProductXmlResponse r = respuesta("05", TEXTO_REAL);
        r.setNumAutorizacion("-1");
        return r;
    }

    @Test
    @DisplayName("Extrae CODIGO 05, isValid=false, validationCompleted=false, message y NUM_AUTORIZACION de la respuesta real, sin IPs")
    void extraeRespuestaReal() {
        GestoPagoValidacionServicio v = servicio.registrar(respuestaReal());

        assertThat(v.getCodigoRespuesta()).isEqualTo("05");
        assertThat(v.getValido()).isFalse();
        assertThat(v.getValidacionCompletada()).isFalse();
        assertThat(v.getMensaje()).isEqualTo("Origen Valido");
        assertThat(v.getNumAutorizacion()).isEqualTo("-1");
        assertThat(v.getIdDistribuidor()).isEqualTo("83");
        assertThat(v.getIpOrigen()).isEqualTo("52.9.155.108");
        assertThat(v.getCodigoDispositivo()).isEqualTo("GPS83-TPV-17");
        assertThat(v.getFechaConsulta()).isNotNull();
        // Ningún dato interno se guarda
        // Solo se guarda la IP de origen: nunca la lista de IP autorizadas
        assertThat(String.valueOf(v.getMensaje()) + v.getNumAutorizacion() + v.getIdDistribuidor() + v.getIpOrigen()
                + v.getCodigoDispositivo()).doesNotContain("163.192.134.186").doesNotContain("3.143.40.3");
        verify(validacionRepository).save(any());
    }

    @Test
    @DisplayName("Los valores salen de la respuesta, no son fijos (isValid=true → Validado)")
    void valoresDinamicos() {
        GestoPagoValidacionServicio v = servicio.registrar(respuesta("01", "{validationCompleted=true, isValid=true, message=Ok}"));
        assertThat(v.getCodigoRespuesta()).isEqualTo("01");
        assertThat(v.getValido()).isTrue();
        assertThat(v.getValidacionCompletada()).isTrue();
        assertThat(v.getNumAutorizacion()).isNull();

        GestoPagoProductXmlResponse conNodo = respuesta("05", "{isValid=false}");
        conNodo.setNumAutorizacion(" -1 ");
        assertThat(servicio.registrar(conNodo).getNumAutorizacion()).isEqualTo("-1");
        // Si no viene en la raíz, se toma del TEXTO cuando el proveedor lo incluye ahí
        assertThat(servicio.registrar(respuesta("05", "{NUM_AUTORIZACION=-1, isValid=false}")).getNumAutorizacion()).isEqualTo("-1");
    }

    @Test
    @DisplayName("Sin datos de validación no se guarda nada")
    void sinDatos() {
        assertThat(servicio.registrar(null)).isNull();
        assertThat(servicio.registrar(new GestoPagoProductXmlResponse())).isNull();
        assertThat(servicio.registrar(respuesta(null, "Operacion realizada"))).isNull();
        verify(validacionRepository, never()).save(any());
    }

    @Test
    @DisplayName("Vincula la última validación a la transacción y usa el UPC y la fecha de la operación original")
    void adjuntaALaTransaccion() {
        LocalDateTime original = LocalDateTime.of(2026, 11, 30, 10, 15, 30);
        GestoPagoTransaccion tx = GestoPagoTransaccion.builder().upc("UPC-123").estado("RECHAZADO").codigoRespuesta("01")
                .fechaCreacion(original).build();
        when(transaccionRepository.findByUpc("UPC-123")).thenReturn(Optional.of(tx));
        when(validacionRepository.findFirstByOrderByFechaConsultaDescIdDesc()).thenReturn(Optional.of(
                GestoPagoValidacionServicio.builder().codigoRespuesta("05").valido(false).validacionCompletada(false)
                        .mensaje("Origen Valido").numAutorizacion("-1").fechaConsulta(original.minusMinutes(2)).build()));

        PagoServicioResponse r = PagoServicioResponse.builder().estado(EstadoPagoServicio.RECHAZADO).upc("UPC-123")
                .codigoProveedor("01").numAutorizacion(null).fechaOperacion(original.plusSeconds(5))
                .comprobante(ComprobantePagoDTO.builder().upc("UPC-123").fechaHora(original.plusSeconds(5)).build())
                .build();

        servicio.adjuntar(r);

        ValidacionServicioDTO v = r.getValidacionServicio();
        assertThat(v.getCodigoRespuesta()).isEqualTo("05");
        assertThat(v.getResultado()).isEqualTo("No validado");
        assertThat(v.getValido()).isFalse();
        assertThat(v.getMensajeProveedor()).isEqualTo("Origen Valido");
        // Se serializa como isValid y message proviene de la respuesta guardada
        String json = assertDoesNotThrow(() -> new com.fasterxml.jackson.databind.ObjectMapper()
                .findAndRegisterModules().writeValueAsString(v));
        assertThat(json).contains("\"isValid\":false").contains("\"mensajeProveedor\":\"Origen Valido\"");
        assertThat(v.getLeyenda()).startsWith("La respuesta del servicio Gesto Pago fue recibida y procesada.");
        assertThat(r.getComprobante().getValidacionServicio()).isEqualTo(v);
        // UPC y fecha originales; la autorización -1 no se presenta como autorización
        assertThat(r.getUpc()).isEqualTo("UPC-123");
        assertThat(r.getFechaOperacion()).isEqualTo(original);
        assertThat(r.getComprobante().getFechaHora()).isEqualTo(original);
        assertThat(r.getNumAutorizacion()).isNull();
        // El estado del pago no cambia
        assertThat(r.getEstado()).isEqualTo(EstadoPagoServicio.RECHAZADO);
        assertThat(tx.getEstado()).isEqualTo("RECHAZADO");
        assertThat(tx.getCodigoRespuesta()).isEqualTo("01");

        ArgumentCaptor<GestoPagoTransaccion> guardada = ArgumentCaptor.forClass(GestoPagoTransaccion.class);
        verify(transaccionRepository).save(guardada.capture());
        assertThat(guardada.getValue().getValidacionCodigo()).isEqualTo("05");
        assertThat(guardada.getValue().getValidacionValida()).isFalse();
    }

    @Test
    @DisplayName("Al volver a consultar (conciliación) conserva la validación guardada con la transacción")
    void conservaValidacionGuardada() {
        GestoPagoTransaccion tx = GestoPagoTransaccion.builder().upc("UPC-9").validacionCodigo("05").validacionValida(false)
                .fechaCreacion(LocalDateTime.of(2026, 11, 1, 8, 0)).build();
        when(transaccionRepository.findByUpc("UPC-9")).thenReturn(Optional.of(tx));
        PagoServicioResponse r = PagoServicioResponse.builder().upc("UPC-9").build();

        servicio.adjuntar(r);

        assertThat(r.getValidacionServicio().getCodigoRespuesta()).isEqualTo("05");
        assertThat(r.getFechaOperacion()).isEqualTo(LocalDateTime.of(2026, 11, 1, 8, 0));
        verify(validacionRepository, never()).findFirstByOrderByFechaConsultaDescIdDesc();
        verify(transaccionRepository, never()).save(any());
    }

    @Test
    @DisplayName("Sin transacción o sin validaciones registradas no agrega nada")
    void sinTransaccionNiValidacion() {
        servicio.adjuntar(null);
        servicio.adjuntar(PagoServicioResponse.builder().build());
        when(transaccionRepository.findByUpc("X")).thenReturn(Optional.empty());
        PagoServicioResponse r = PagoServicioResponse.builder().upc("X").build();
        servicio.adjuntar(r);
        assertThat(r.getValidacionServicio()).isNull();

        GestoPagoTransaccion tx = GestoPagoTransaccion.builder().upc("Y").build();
        when(transaccionRepository.findByUpc("Y")).thenReturn(Optional.of(tx));
        when(validacionRepository.findFirstByOrderByFechaConsultaDescIdDesc()).thenReturn(Optional.empty());
        PagoServicioResponse r2 = PagoServicioResponse.builder().upc("Y").build();
        servicio.adjuntar(r2);
        assertThat(r2.getValidacionServicio()).isNull();
    }

    @SuppressWarnings("unchecked")
    private org.springframework.beans.factory.ObjectProvider<GestoPagoProductoService> proveedor(GestoPagoProductoService productos) {
        org.springframework.beans.factory.ObjectProvider<GestoPagoProductoService> p =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(p.getIfAvailable()).thenReturn(productos);
        return p;
    }

    @Test
    @DisplayName("En cada operación consulta la validación real y guarda NUM_AUTORIZACION y MENSAJE con la transacción")
    void consultaValidacionEnCadaOperacion() {
        GestoPagoProductoService productos = mock(GestoPagoProductoService.class);
        when(productos.consultarValidacionServicio()).thenReturn(GestoPagoValidacionServicio.builder()
                .codigoRespuesta("05").valido(false).validacionCompletada(false).mensaje("Origen Valido")
                .numAutorizacion("-1").fechaConsulta(LocalDateTime.of(2026, 12, 1, 9, 0)).build());
        servicio.setProductoServiceProvider(proveedor(productos));
        GestoPagoTransaccion tx = GestoPagoTransaccion.builder().upc("UPC-N1").estado("APLICADO")
                .fechaCreacion(LocalDateTime.of(2026, 12, 1, 9, 0, 5)).build();
        when(transaccionRepository.findByUpc("UPC-N1")).thenReturn(Optional.of(tx));
        PagoServicioResponse r = PagoServicioResponse.builder().estado(EstadoPagoServicio.APLICADO).upc("UPC-N1").build();

        servicio.adjuntar(r);

        assertThat(r.getValidacionServicio().getNumAutorizacion()).isEqualTo("-1");
        assertThat(r.getValidacionServicio().getMensajeProveedor()).isEqualTo("Origen Valido");
        assertThat(r.getValidacionServicio().getCodigoRespuesta()).isEqualTo("05");
        assertThat(tx.getValidacionNumAutorizacion()).isEqualTo("-1");
        // El estado del pago y su autorización no cambian
        assertThat(r.getEstado()).isEqualTo(EstadoPagoServicio.APLICADO);
        assertThat(r.getNumAutorizacion()).isNull();
        verify(validacionRepository, never()).findFirstByOrderByFechaConsultaDescIdDesc();
    }

    @Test
    @DisplayName("Si GestoPago no responde, usa la última validación registrada")
    void respaldoSiGestoPagoNoResponde() {
        GestoPagoProductoService productos = mock(GestoPagoProductoService.class);
        when(productos.consultarValidacionServicio()).thenThrow(new RuntimeException("timeout"));
        servicio.setProductoServiceProvider(proveedor(productos));
        when(validacionRepository.findFirstByOrderByFechaConsultaDescIdDesc()).thenReturn(Optional.of(
                GestoPagoValidacionServicio.builder().codigoRespuesta("05").valido(false).mensaje("Origen Valido")
                        .numAutorizacion("-1").fechaConsulta(LocalDateTime.of(2026, 11, 30, 8, 0)).build()));
        GestoPagoTransaccion tx = GestoPagoTransaccion.builder().upc("UPC-N2").fechaCreacion(LocalDateTime.now()).build();
        when(transaccionRepository.findByUpc("UPC-N2")).thenReturn(Optional.of(tx));
        PagoServicioResponse r = PagoServicioResponse.builder().upc("UPC-N2").build();

        servicio.adjuntar(r);

        assertThat(r.getValidacionServicio().getNumAutorizacion()).isEqualTo("-1");

        // Sin servicio de productos disponible también recurre a la última registrada
        servicio.setProductoServiceProvider(proveedor(null));
        GestoPagoTransaccion tx2 = GestoPagoTransaccion.builder().upc("UPC-N3").fechaCreacion(LocalDateTime.now()).build();
        when(transaccionRepository.findByUpc("UPC-N3")).thenReturn(Optional.of(tx2));
        PagoServicioResponse r2 = PagoServicioResponse.builder().upc("UPC-N3").build();
        servicio.adjuntar(r2);
        assertThat(r2.getValidacionServicio().getMensajeProveedor()).isEqualTo("Origen Valido");
    }

    @Test
    @DisplayName("Respuesta XML real de getProductList.do: lee NUM_AUTORIZACION de la raíz, CODIGO 05, message e isValid")
    void leeElXmlRealDelProveedor() throws Exception {
        String xml = "<?xml version='1.0' encoding='UTF-8'?><RESPONSE> <NUM_AUTORIZACION>-1</NUM_AUTORIZACION><MENSAJE>"
                + "<CODIGO>05</CODIGO><TEXTO>" + TEXTO_REAL + "</TEXTO></MENSAJE></RESPONSE>";
        GestoPagoProductXmlResponse respuesta = new com.fasterxml.jackson.dataformat.xml.XmlMapper()
                .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
                .readValue(xml, GestoPagoProductXmlResponse.class);

        GestoPagoValidacionServicio v = servicio.registrar(respuesta);

        assertThat(v.getNumAutorizacion()).isEqualTo("-1");
        assertThat(v.getCodigoRespuesta()).isEqualTo("05");
        assertThat(v.getMensaje()).isEqualTo("Origen Valido");
        assertThat(v.getValido()).isFalse();
    }

    @Test
    @DisplayName("validarOrigen consulta GestoPago en vivo; si falla o no hay servicio devuelve vacío (nunca una validación vieja)")
    void validarOrigenEnVivo() {
        assertThat(servicio.validarOrigen()).isEmpty();

        GestoPagoProductoService productos = mock(GestoPagoProductoService.class);
        GestoPagoValidacionServicio actual = GestoPagoValidacionServicio.builder().codigoRespuesta("05").valido(false).build();
        when(productos.consultarValidacionServicio()).thenReturn(actual).thenThrow(new RuntimeException("timeout"));
        servicio.setProductoServiceProvider(proveedor(productos));

        assertThat(servicio.validarOrigen()).contains(actual);
        assertThat(servicio.validarOrigen()).isEmpty();
        verifyNoInteractions(validacionRepository);
    }

    @Test
    @DisplayName("vincular copia a la transacción código, resultado, mensaje y NUM_AUTORIZACION")
    void vinculaLaValidacion() {
        GestoPagoTransaccion tx = GestoPagoTransaccion.builder().upc("U1").build();

        servicio.vincular(tx, GestoPagoValidacionServicio.builder().codigoRespuesta("05").valido(false).validacionCompletada(false)
                .mensaje("Origen Valido").numAutorizacion("-1").fechaConsulta(LocalDateTime.of(2026, 12, 1, 9, 0)).build());

        assertThat(tx.getValidacionCodigo()).isEqualTo("05");
        assertThat(tx.getValidacionValida()).isFalse();
        assertThat(tx.getValidacionMensaje()).isEqualTo("Origen Valido");
        assertThat(tx.getValidacionNumAutorizacion()).isEqualTo("-1");
    }
}

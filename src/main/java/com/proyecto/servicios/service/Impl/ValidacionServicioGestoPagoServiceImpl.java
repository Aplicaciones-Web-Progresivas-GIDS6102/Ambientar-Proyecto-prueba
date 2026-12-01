package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.entity.gestopago.GestoPagoTransaccion;
import com.proyecto.servicios.entity.gestopago.GestoPagoValidacionServicio;
import com.proyecto.servicios.model.gestopago.GestoPagoProductXmlResponse;
import com.proyecto.servicios.model.gestopago.PagoServicioResponse;
import com.proyecto.servicios.model.gestopago.ValidacionServicioDTO;
import com.proyecto.servicios.repositorys.gestopago.GestoPagoTransaccionRepository;
import com.proyecto.servicios.repositorys.gestopago.GestoPagoValidacionServicioRepository;
import com.proyecto.servicios.service.TextoProveedor;
import com.proyecto.servicios.service.ValidacionServicioGestoPagoService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * La respuesta real de getProductList.do trae en MENSAJE el CODIGO (p. ej. "05") y en TEXTO un mapa como
 * {@code {validationCompleted=false, codigoDispositivo=..., IP=..., isValid=false, validIPS=..., message=Origen Valido,
 * idDistribuidor=83}}. Solo se extraen los campos de negocio; IPs, dispositivo y tokens se descartan.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class ValidacionServicioGestoPagoServiceImpl implements ValidacionServicioGestoPagoService {

    private static final Pattern VALIDATION_COMPLETED = campo("validationCompleted", "(true|false)");
    private static final Pattern IS_VALID = campo("isValid", "(true|false)");
    private static final Pattern MESSAGE = campo("message", "([^,}]*)");
    private static final Pattern NUM_AUTORIZACION = campo("NUM_AUTORIZACION", "(-?\\d+)");
    private static final Pattern ID_DISTRIBUIDOR = campo("idDistribuidor", "(\\d+)");

    private final GestoPagoValidacionServicioRepository validacionRepository;
    private final GestoPagoTransaccionRepository transaccionRepository;

    /** Para consultar la validación real en cada operación (inyección diferida: evita dependencia circular). */
    private org.springframework.beans.factory.ObjectProvider<com.proyecto.servicios.service.GestoPagoProductoService> productoServiceProvider;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setProductoServiceProvider(
            org.springframework.beans.factory.ObjectProvider<com.proyecto.servicios.service.GestoPagoProductoService> provider) {
        this.productoServiceProvider = provider;
    }

    @Override
    public java.util.Optional<GestoPagoValidacionServicio> validarOrigen() {
        if (productoServiceProvider == null) {
            return java.util.Optional.empty();
        }
        try {
            com.proyecto.servicios.service.GestoPagoProductoService productos = productoServiceProvider.getIfAvailable();
            return java.util.Optional.ofNullable(productos != null ? productos.consultarValidacionServicio() : null);
        } catch (Exception e) {
            log.warn("No se pudo consultar la validación de origen de GestoPago: {}", e.getMessage());
            return java.util.Optional.empty();
        }
    }

    @Override
    public void vincular(GestoPagoTransaccion tx, GestoPagoValidacionServicio v) {
        tx.setValidacionCodigo(v.getCodigoRespuesta());
        tx.setValidacionValida(v.getValido());
        tx.setValidacionCompletada(v.getValidacionCompletada());
        tx.setValidacionMensaje(v.getMensaje());
        tx.setValidacionNumAutorizacion(v.getNumAutorizacion());
        tx.setValidacionIdDistribuidor(v.getIdDistribuidor());
        tx.setValidacionDispositivo(v.getCodigoDispositivo());
        tx.setValidacionIp(v.getIpOrigen());
        tx.setValidacionFecha(v.getFechaConsulta());
    }

    /** Validación real consultada en este momento; si GestoPago no responde, la última registrada. */
    private java.util.Optional<GestoPagoValidacionServicio> validacionActual() {
        if (productoServiceProvider != null) {
            try {
                com.proyecto.servicios.service.GestoPagoProductoService productos = productoServiceProvider.getIfAvailable();
                GestoPagoValidacionServicio consultada = productos != null ? productos.consultarValidacionServicio() : null;
                if (consultada != null) {
                    return java.util.Optional.of(consultada);
                }
            } catch (Exception e) {
                log.warn("No se pudo consultar la validación de GestoPago; se usa la última registrada: {}", e.getMessage());
            }
        }
        return validacionRepository.findFirstByOrderByFechaConsultaDescIdDesc();
    }

    private static Pattern campo(String nombre, String valor) {
        return Pattern.compile("(?:^|[{,\\s])" + nombre + "\\s*=\\s*" + valor);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public GestoPagoValidacionServicio registrar(GestoPagoProductXmlResponse respuesta) {
        GestoPagoValidacionServicio validacion = extraer(respuesta, LocalDateTime.now());
        if (validacion == null) {
            return null;
        }
        GestoPagoValidacionServicio guardada = validacionRepository.save(validacion);
        log.info("Validación de GestoPago registrada: codigo={}, isValid={}, validationCompleted={}",
                guardada.getCodigoRespuesta(), guardada.getValido(), guardada.getValidacionCompletada());
        return guardada;
    }

    /** Extrae los campos de negocio de la respuesta; null si no hay código ni datos de validación. */
    static GestoPagoValidacionServicio extraer(GestoPagoProductXmlResponse respuesta, LocalDateTime fecha) {
        if (respuesta == null || respuesta.getMensaje() == null) {
            return null;
        }
        GestoPagoProductXmlResponse.MensajeXml mensaje = respuesta.getMensaje();
        String texto = mensaje.getTexto() == null ? "" : mensaje.getTexto();
        String codigo = mensaje.getCodigo() == null ? null : mensaje.getCodigo().trim();
        Boolean completada = booleano(VALIDATION_COMPLETED, texto);
        Boolean valido = booleano(IS_VALID, texto);
        if ((codigo == null || codigo.isEmpty()) && completada == null && valido == null) {
            return null;
        }
        String numAutorizacion = respuesta.getNumAutorizacion() != null && !respuesta.getNumAutorizacion().isBlank()
                ? respuesta.getNumAutorizacion().trim() : texto(NUM_AUTORIZACION, texto);
        String mensajeProveedor = texto(MESSAGE, texto);
        return GestoPagoValidacionServicio.builder()
                .codigoRespuesta(codigo)
                .validacionCompletada(completada)
                .valido(valido)
                .mensaje(mensajeProveedor != null && mensajeProveedor.length() > 255 ? mensajeProveedor.substring(0, 255) : mensajeProveedor)
                .numAutorizacion(numAutorizacion)
                .idDistribuidor(texto(ID_DISTRIBUIDOR, texto))
                .codigoDispositivo(TextoProveedor.valor(texto, "codigoDispositivo", "([^,}]*)"))
                .ipOrigen(TextoProveedor.valor(texto, "IP", "(\\d{1,3}(?:\\.\\d{1,3}){3})"))
                .fechaConsulta(fecha)
                .build();
    }

    private static Boolean booleano(Pattern patron, String texto) {
        String valor = texto(patron, texto);
        return valor == null ? null : Boolean.valueOf(valor);
    }

    private static String texto(Pattern patron, String texto) {
        Matcher m = patron.matcher(texto);
        if (!m.find()) {
            return null;
        }
        String valor = m.group(1).trim();
        return valor.isEmpty() ? null : valor;
    }

    @Override
    @Transactional
    public void adjuntar(PagoServicioResponse respuesta) {
        if (respuesta == null || respuesta.getUpc() == null) {
            return;
        }
        GestoPagoTransaccion tx = transaccionRepository.findByUpc(respuesta.getUpc()).orElse(null);
        if (tx == null) {
            return;
        }
        if (tx.getValidacionCodigo() == null && tx.getValidacionValida() == null) {
            validacionActual().ifPresent(v -> {
                vincular(tx, v);
                transaccionRepository.save(tx);
            });
        }

        // Fecha y UPC de la operación original (no los de la consulta o la descarga del comprobante).
        if (tx.getFechaCreacion() != null) {
            respuesta.setFechaOperacion(tx.getFechaCreacion());
            if (respuesta.getComprobante() != null) {
                respuesta.getComprobante().setFechaHora(tx.getFechaCreacion());
            }
        }
        ValidacionServicioDTO dto = aDto(tx);
        respuesta.setValidacionServicio(dto);
        if (respuesta.getComprobante() != null) {
            respuesta.getComprobante().setValidacionServicio(dto);
        }
    }

    static ValidacionServicioDTO aDto(GestoPagoTransaccion tx) {
        if (tx.getValidacionCodigo() == null && tx.getValidacionValida() == null) {
            return null;
        }
        return ValidacionServicioDTO.builder()
                .codigoRespuesta(tx.getValidacionCodigo())
                .resultado(Boolean.TRUE.equals(tx.getValidacionValida())
                        ? ValidacionServicioDTO.RESULTADO_VALIDADO : ValidacionServicioDTO.RESULTADO_NO_VALIDADO)
                .validacionCompletada(tx.getValidacionCompletada())
                .valido(tx.getValidacionValida())
                .mensajeProveedor(tx.getValidacionMensaje())
                .numAutorizacion(tx.getValidacionNumAutorizacion())
                .idDistribuidor(tx.getValidacionIdDistribuidor())
                .codigoDispositivo(tx.getValidacionDispositivo())
                .ipOrigen(tx.getValidacionIp())
                .fechaConsulta(tx.getValidacionFecha())
                .leyenda(ValidacionServicioDTO.LEYENDA)
                .build();
    }
}

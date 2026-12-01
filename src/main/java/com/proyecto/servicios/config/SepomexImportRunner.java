package com.proyecto.servicios.config;

import com.proyecto.servicios.repositorys.catalogo.CodigoPostalRepository;
import com.proyecto.servicios.service.SepomexCargaEstado;
import com.proyecto.servicios.service.SepomexDescargaService;
import com.proyecto.servicios.service.SepomexImportService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Deja cargado el catálogo oficial de códigos postales (SEPOMEX) sin intervención manual.
 *
 * <p>Si la tabla codigos_postales está vacía, la carga en segundo plano (no retrasa el arranque):
 * primero desde el archivo indicado en {@code sepomex.archivo} (si existe) y, si no, descargándolo de Correos de México.
 * Si falla, reintenta; mientras tanto el formulario ofrece elegir estado y municipio.
 */
@Component
@Slf4j
public class SepomexImportRunner implements ApplicationRunner {

    private final SepomexImportService importService;
    private final SepomexDescargaService descargaService;
    private final CodigoPostalRepository codigoPostalRepository;
    private final SepomexCargaEstado estado;
    private final String rutaArchivo;
    private final boolean descargaHabilitada;
    private final int intentos;
    private final long esperaMs;

    public SepomexImportRunner(SepomexImportService importService,
                               SepomexDescargaService descargaService,
                               CodigoPostalRepository codigoPostalRepository,
                               SepomexCargaEstado estado,
                               @Value("${sepomex.archivo:}") String rutaArchivo,
                               @Value("${sepomex.descarga.habilitada:true}") boolean descargaHabilitada,
                               @Value("${sepomex.descarga.intentos:6}") int intentos,
                               @Value("${sepomex.descarga.espera-minutos:5}") long esperaMinutos) {
        this.importService = importService;
        this.descargaService = descargaService;
        this.codigoPostalRepository = codigoPostalRepository;
        this.estado = estado;
        this.rutaArchivo = rutaArchivo;
        this.descargaHabilitada = descargaHabilitada;
        this.intentos = Math.max(1, intentos);
        this.esperaMs = Math.max(0, esperaMinutos) * 60_000L;
    }

    @Override
    public void run(ApplicationArguments args) {
        long existentes;
        try {
            existentes = codigoPostalRepository.count();
        } catch (RuntimeException e) {
            log.error("No se pudo consultar el catálogo de códigos postales: {}", e.getMessage());
            return;
        }
        if (existentes > 0) {
            log.info("El catálogo de códigos postales ya está cargado ({} asentamientos).", existentes);
            return;
        }
        if (!hayOrigen()) {
            log.warn("El catálogo de códigos postales está vacío y la descarga automática está deshabilitada "
                    + "(sepomex.descarga.habilitada=false y sin sepomex.archivo).");
            return;
        }
        estado.iniciar();
        Thread hilo = new Thread(this::cargarConReintentos, "sepomex-carga");
        hilo.setDaemon(true);
        hilo.start();
    }

    private boolean hayOrigen() {
        return descargaHabilitada || archivoLegible();
    }

    private boolean archivoLegible() {
        return rutaArchivo != null && !rutaArchivo.isBlank() && Files.isReadable(Path.of(rutaArchivo));
    }

    /** Carga el catálogo; ante un fallo espera y reintenta. Pública para poder probarla sin hilos. */
    public boolean cargarConReintentos() {
        estado.iniciar();
        try {
            for (int intento = 1; intento <= intentos; intento++) {
                try {
                    int total = archivoLegible()
                            ? importService.importarSiVacia(() -> Files.newBufferedReader(Path.of(rutaArchivo), java.nio.charset.StandardCharsets.ISO_8859_1))
                            : importService.importarSiVacia(descargaService::abrirCatalogoOficial);
                    if (total == SepomexImportService.OMITIDO) {
                        return true; // ya estaba cargado o lo está cargando otra instancia
                    }
                    log.info("Catálogo de códigos postales cargado: {} asentamientos.", total);
                    return true;
                } catch (RuntimeException e) {
                    log.error("No se pudo cargar el catálogo de códigos postales (intento {}/{}): {}", intento, intentos, e.getMessage());
                }
                if (intento < intentos && !esperar()) {
                    return false;
                }
            }
            log.error("El catálogo de códigos postales sigue sin cargarse. Se usará la selección de estado y municipio; "
                    + "reinicie el servicio o configure SEPOMEX_ARCHIVO para volver a intentarlo.");
            return false;
        } finally {
            estado.terminar();
        }
    }

    private boolean esperar() {
        try {
            Thread.sleep(esperaMs);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}

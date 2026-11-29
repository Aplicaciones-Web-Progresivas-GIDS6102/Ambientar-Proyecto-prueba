package com.proyecto.servicios.config;

import com.proyecto.servicios.repositorys.catalogo.CodigoPostalRepository;
import com.proyecto.servicios.service.SepomexImportService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Carga el catálogo oficial de SEPOMEX al iniciar, solo si se configuró la ruta del archivo
 * (propiedad sepomex.archivo / variable SEPOMEX_ARCHIVO) y la tabla codigos_postales está vacía.
 */
@Component
@Slf4j
public class SepomexImportRunner implements ApplicationRunner {

    private final SepomexImportService importService;
    private final CodigoPostalRepository codigoPostalRepository;
    private final String rutaArchivo;

    public SepomexImportRunner(SepomexImportService importService,
                               CodigoPostalRepository codigoPostalRepository,
                               @Value("${sepomex.archivo:}") String rutaArchivo) {
        this.importService = importService;
        this.codigoPostalRepository = codigoPostalRepository;
        this.rutaArchivo = rutaArchivo;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (rutaArchivo == null || rutaArchivo.isBlank()) {
            return;
        }
        Path archivo = Path.of(rutaArchivo);
        if (!Files.isReadable(archivo)) {
            log.warn("No se encontró el archivo SEPOMEX configurado en '{}'. Se omite la importación.", rutaArchivo);
            return;
        }
        if (codigoPostalRepository.count() > 0) {
            log.info("El catálogo de códigos postales ya está cargado. Se omite la importación.");
            return;
        }
        try {
            importService.importarArchivo(archivo);
        } catch (RuntimeException e) {
            log.error("Falló la importación del catálogo SEPOMEX: {}", e.getMessage());
        }
    }
}

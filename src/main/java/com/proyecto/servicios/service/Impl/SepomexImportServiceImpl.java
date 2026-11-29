package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.entity.catalogo.CodigoPostal;
import com.proyecto.servicios.exception.ValidacionNegocioException;
import com.proyecto.servicios.repositorys.catalogo.CodigoPostalRepository;
import com.proyecto.servicios.service.SepomexImportService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Lector del formato oficial de SEPOMEX: archivo de texto separado por '|' en ISO-8859-1, con una línea
 * de leyenda y una línea de encabezados (d_codigo|d_asenta|d_tipo_asenta|D_mnpio|d_estado|d_ciudad|...).
 * Las columnas se localizan por el nombre del encabezado, no por su posición.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SepomexImportServiceImpl implements SepomexImportService {

    private static final int TAMANO_LOTE = 1000;

    private final CodigoPostalRepository codigoPostalRepository;

    @Override
    public int importarArchivo(Path archivo) {
        try (BufferedReader lector = Files.newBufferedReader(archivo, StandardCharsets.ISO_8859_1)) {
            return importar(lector);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer el archivo SEPOMEX: " + archivo, e);
        }
    }

    @Override
    @Transactional
    public int importar(BufferedReader lector) {
        try {
            Map<String, Integer> columnas = null;
            List<CodigoPostal> lote = new ArrayList<>(TAMANO_LOTE);
            int total = 0;
            String linea;
            while ((linea = lector.readLine()) != null) {
                if (linea.isBlank()) {
                    continue;
                }
                String[] campos = linea.split("\\|", -1);
                if (columnas == null) {
                    if (linea.toLowerCase(Locale.ROOT).startsWith("d_codigo")) {
                        columnas = indexarEncabezados(campos);
                    }
                    continue;
                }
                CodigoPostal registro = convertir(campos, columnas);
                if (registro != null) {
                    lote.add(registro);
                    total++;
                }
                if (lote.size() >= TAMANO_LOTE) {
                    codigoPostalRepository.saveAll(lote);
                    lote.clear();
                }
            }
            if (columnas == null) {
                throw new ValidacionNegocioException("El archivo no tiene el encabezado oficial de SEPOMEX (d_codigo|d_asenta|...).");
            }
            if (!lote.isEmpty()) {
                codigoPostalRepository.saveAll(lote);
            }
            log.info("Importación SEPOMEX finalizada: {} asentamientos cargados.", total);
            return total;
        } catch (IOException e) {
            throw new UncheckedIOException("Error al leer el catálogo SEPOMEX.", e);
        }
    }

    private static Map<String, Integer> indexarEncabezados(String[] encabezados) {
        Map<String, Integer> indice = new HashMap<>();
        for (int i = 0; i < encabezados.length; i++) {
            indice.put(encabezados[i].trim().toLowerCase(Locale.ROOT), i);
        }
        for (String requerida : List.of("d_codigo", "d_asenta", "d_mnpio", "d_estado")) {
            if (!indice.containsKey(requerida)) {
                throw new ValidacionNegocioException("Falta la columna obligatoria '" + requerida + "' en el archivo SEPOMEX.");
            }
        }
        return indice;
    }

    private static CodigoPostal convertir(String[] campos, Map<String, Integer> columnas) {
        String cp = valor(campos, columnas, "d_codigo");
        String asentamiento = valor(campos, columnas, "d_asenta");
        String municipio = valor(campos, columnas, "d_mnpio");
        String estado = valor(campos, columnas, "d_estado");
        if (cp == null || !cp.matches("^\\d{5}$") || asentamiento == null || municipio == null || estado == null) {
            return null;
        }
        return CodigoPostal.builder()
                .codigoPostal(cp)
                .asentamiento(asentamiento)
                .tipoAsentamiento(valor(campos, columnas, "d_tipo_asenta"))
                .municipio(municipio)
                .estado(estado)
                .ciudad(valor(campos, columnas, "d_ciudad"))
                .zona(valor(campos, columnas, "d_zona"))
                .claveEstado(valor(campos, columnas, "c_estado"))
                .claveMunicipio(valor(campos, columnas, "c_mnpio"))
                .idAsentamiento(valor(campos, columnas, "id_asenta_cpcons"))
                .build();
    }

    private static String valor(String[] campos, Map<String, Integer> columnas, String nombre) {
        Integer i = columnas.get(nombre);
        if (i == null || i >= campos.length) {
            return null;
        }
        String v = campos[i].trim();
        return v.isEmpty() ? null : v;
    }
}

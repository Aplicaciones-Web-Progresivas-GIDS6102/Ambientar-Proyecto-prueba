package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.exception.ValidacionNegocioException;
import com.proyecto.servicios.service.SepomexImportService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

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
 *
 * <p>Los ~160 mil asentamientos se insertan por JDBC en lotes y en una sola transacción: no se mantienen entidades en
 * memoria y las consultas nunca ven un catálogo a medias.
 */
@Service
@Slf4j
public class SepomexImportServiceImpl implements SepomexImportService {

    private static final int TAMANO_LOTE = 2000;
    /** Identificador del candado consultivo de PostgreSQL que serializa la carga del catálogo. */
    private static final long CANDADO_CARGA = 7_240_001L;

    private static final String INSERTAR = "INSERT INTO codigos_postales (codigo_postal, asentamiento, tipo_asentamiento, "
            + "municipio, estado, ciudad, zona, clave_estado, clave_municipio, id_asentamiento) VALUES (?,?,?,?,?,?,?,?,?,?)";

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transaccion;

    public SepomexImportServiceImpl(JdbcTemplate jdbcTemplate, PlatformTransactionManager transactionManager) {
        this.jdbcTemplate = jdbcTemplate;
        this.transaccion = new TransactionTemplate(transactionManager);
    }

    @Override
    public int importarArchivo(Path archivo) {
        try (BufferedReader lector = Files.newBufferedReader(archivo, StandardCharsets.ISO_8859_1)) {
            return importar(lector);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer el archivo SEPOMEX: " + archivo, e);
        }
    }

    @Override
    public int importar(BufferedReader lector) {
        Integer total = transaccion.execute(status -> cargar(lector));
        return total == null ? 0 : total;
    }

    @Override
    public int importarSiVacia(OrigenCatalogo origen) {
        Integer total = transaccion.execute(status -> {
            Boolean candado = jdbcTemplate.queryForObject("SELECT pg_try_advisory_xact_lock(?)", Boolean.class, CANDADO_CARGA);
            if (!Boolean.TRUE.equals(candado)) {
                log.info("Otra instancia está cargando el catálogo SEPOMEX. Se omite esta carga.");
                return OMITIDO;
            }
            Long existentes = jdbcTemplate.queryForObject("SELECT count(*) FROM codigos_postales", Long.class);
            if (existentes != null && existentes > 0) {
                log.info("El catálogo de códigos postales ya está cargado ({} asentamientos). Se omite la carga.", existentes);
                return OMITIDO;
            }
            try (BufferedReader lector = origen.abrir()) {
                return cargar(lector);
            } catch (IOException e) {
                throw new UncheckedIOException("No se pudo leer el catálogo SEPOMEX.", e);
            }
        });
        return total == null ? OMITIDO : total;
    }

    private int cargar(BufferedReader lector) {
        try {
            Map<String, Integer> columnas = null;
            List<Object[]> lote = new ArrayList<>(TAMANO_LOTE);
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
                Object[] registro = convertir(campos, columnas);
                if (registro != null) {
                    lote.add(registro);
                    total++;
                }
                if (lote.size() >= TAMANO_LOTE) {
                    jdbcTemplate.batchUpdate(INSERTAR, lote);
                    lote.clear();
                }
            }
            if (columnas == null) {
                throw new ValidacionNegocioException("El archivo no tiene el encabezado oficial de SEPOMEX (d_codigo|d_asenta|...).");
            }
            if (!lote.isEmpty()) {
                jdbcTemplate.batchUpdate(INSERTAR, lote);
            }
            if (total == 0) {
                throw new ValidacionNegocioException("El archivo SEPOMEX no contiene asentamientos válidos.");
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

    private static Object[] convertir(String[] campos, Map<String, Integer> columnas) {
        String cp = valor(campos, columnas, "d_codigo");
        String asentamiento = valor(campos, columnas, "d_asenta");
        String municipio = valor(campos, columnas, "d_mnpio");
        String estado = valor(campos, columnas, "d_estado");
        if (cp == null || !cp.matches("^\\d{5}$") || asentamiento == null || municipio == null || estado == null) {
            return null;
        }
        return new Object[]{
                cp,
                asentamiento,
                valor(campos, columnas, "d_tipo_asenta"),
                municipio,
                estado,
                valor(campos, columnas, "d_ciudad"),
                valor(campos, columnas, "d_zona"),
                valor(campos, columnas, "c_estado"),
                valor(campos, columnas, "c_mnpio"),
                valor(campos, columnas, "id_asenta_cpcons")
        };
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

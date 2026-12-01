package com.proyecto.servicios.service;

import com.proyecto.servicios.exception.ValidacionNegocioException;
import com.proyecto.servicios.service.Impl.SepomexImportServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SepomexImportServiceImplTest {

    @Mock private JdbcTemplate jdbcTemplate;
    @Mock private PlatformTransactionManager transactionManager;
    private SepomexImportServiceImpl service;

    private static final String ARCHIVO = String.join("\n",
            "El Catálogo Nacional de Códigos Postales, es elaborado por Correos de México...",
            "d_codigo|d_asenta|d_tipo_asenta|D_mnpio|d_estado|d_ciudad|d_CP|c_estado|c_oficina|c_CP|c_tipo_asenta|c_mnpio|id_asenta_cpcons|d_zona|c_cve_ciudad",
            "03100|Del Valle Centro|Colonia|Benito Juárez|Ciudad de México|Ciudad de México|03101|09|03101||09|014|0001|Urbano|03",
            "03100|Del Valle Norte|Colonia|Benito Juárez|Ciudad de México|Ciudad de México|03101|09|03101||09|014|0002|Urbano|03",
            "",
            "ABCDE|Registro inválido|Colonia|X|Y||||||||||",
            "20000|Zona Centro|Colonia|Aguascalientes|Aguascalientes||20001|01|20001||09|001|0001|Urbano|");

    @BeforeEach
    void setUp() {
        service = new SepomexImportServiceImpl(jdbcTemplate, transactionManager);
    }

    @Test
    @DisplayName("Importa el formato oficial por JDBC en lote, localizando las columnas por encabezado")
    @SuppressWarnings("unchecked")
    void importaFormatoOficial() {
        int total = service.importar(new BufferedReader(new StringReader(ARCHIVO)));

        assertThat(total).isEqualTo(3);
        ArgumentCaptor<List<Object[]>> captor = ArgumentCaptor.forClass(List.class);
        verify(jdbcTemplate).batchUpdate(contains("INSERT INTO codigos_postales"), captor.capture());
        Object[] primero = captor.getValue().get(0);
        assertThat(primero).containsExactly("03100", "Del Valle Centro", "Colonia", "Benito Juárez", "Ciudad de México",
                "Ciudad de México", "Urbano", "09", "014", "0001");
        assertThat(captor.getValue().get(2)[5]).isNull(); // ciudad vacía → null
        verify(transactionManager).commit(any());
    }

    @Test
    @DisplayName("Rechaza archivos sin el encabezado oficial, sin columnas obligatorias o sin registros válidos")
    void rechazaArchivosInvalidos() {
        assertThatThrownBy(() -> service.importar(new BufferedReader(new StringReader("hola|mundo\n1|2"))))
                .isInstanceOf(ValidacionNegocioException.class).hasMessageContaining("encabezado oficial");
        assertThatThrownBy(() -> service.importar(new BufferedReader(new StringReader("d_codigo|d_asenta\n03100|X"))))
                .hasMessageContaining("d_mnpio");
        assertThatThrownBy(() -> service.importar(new BufferedReader(new StringReader(
                "d_codigo|d_asenta|D_mnpio|d_estado\nABCDE|X|Y|Z"))))
                .hasMessageContaining("no contiene asentamientos válidos");
        verify(jdbcTemplate, never()).batchUpdate(anyString(), anyList());
        verify(transactionManager, never()).commit(any()); // la transacción se revierte
    }

    @Test
    @DisplayName("Lee el archivo en ISO-8859-1 desde disco")
    void importaArchivoDesdeDisco(@TempDir Path dir) throws Exception {
        Path archivo = dir.resolve("CPdescarga.txt");
        Files.writeString(archivo, ARCHIVO, StandardCharsets.ISO_8859_1);

        assertThat(service.importarArchivo(archivo)).isEqualTo(3);
        assertThatThrownBy(() -> service.importarArchivo(dir.resolve("no-existe.txt")))
                .isInstanceOf(UncheckedIOException.class);
    }

    @Test
    @DisplayName("importarSiVacia: con la tabla vacía y el candado libre, carga el catálogo")
    void importarSiVaciaCarga() {
        when(jdbcTemplate.queryForObject(contains("pg_try_advisory_xact_lock"), eq(Boolean.class), anyLong())).thenReturn(true);
        when(jdbcTemplate.queryForObject(contains("count(*)"), eq(Long.class))).thenReturn(0L);

        int total = service.importarSiVacia(() -> new BufferedReader(new StringReader(ARCHIVO)));

        assertThat(total).isEqualTo(3);
    }

    @Test
    @DisplayName("importarSiVacia: si ya hay datos u otra instancia tiene el candado, no abre ni importa nada")
    void importarSiVaciaOmite() {
        SepomexImportService.OrigenCatalogo origen = mock(SepomexImportService.OrigenCatalogo.class);
        when(jdbcTemplate.queryForObject(contains("pg_try_advisory_xact_lock"), eq(Boolean.class), anyLong()))
                .thenReturn(false, true);
        when(jdbcTemplate.queryForObject(contains("count(*)"), eq(Long.class))).thenReturn(159591L);

        assertThat(service.importarSiVacia(origen)).isEqualTo(SepomexImportService.OMITIDO); // candado ocupado
        assertThat(service.importarSiVacia(origen)).isEqualTo(SepomexImportService.OMITIDO); // ya cargado

        verifyNoInteractions(origen);
        verify(jdbcTemplate, never()).batchUpdate(anyString(), anyList());
    }

    @Test
    @DisplayName("importarSiVacia: un error de lectura se propaga y revierte la carga")
    void importarSiVaciaErrorDeLectura() {
        when(jdbcTemplate.queryForObject(contains("pg_try_advisory_xact_lock"), eq(Boolean.class), anyLong())).thenReturn(true);
        when(jdbcTemplate.queryForObject(contains("count(*)"), eq(Long.class))).thenReturn(0L);

        assertThatThrownBy(() -> service.importarSiVacia(() -> {
            throw new IOException("sin red");
        })).isInstanceOf(UncheckedIOException.class);
        verify(transactionManager, never()).commit(any());
    }
}

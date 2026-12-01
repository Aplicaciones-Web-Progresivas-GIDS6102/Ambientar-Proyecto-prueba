package com.proyecto.servicios.config;

import com.proyecto.servicios.repositorys.catalogo.CodigoPostalRepository;
import com.proyecto.servicios.service.SepomexCargaEstado;
import com.proyecto.servicios.service.SepomexDescargaService;
import com.proyecto.servicios.service.SepomexImportService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SepomexImportRunnerTest {

    private SepomexImportService importService;
    private SepomexDescargaService descargaService;
    private CodigoPostalRepository repositorio;
    private SepomexCargaEstado estado;

    @BeforeEach
    void setUp() {
        importService = mock(SepomexImportService.class);
        descargaService = mock(SepomexDescargaService.class);
        repositorio = mock(CodigoPostalRepository.class);
        estado = new SepomexCargaEstado();
    }

    private SepomexImportRunner runner(String archivo, boolean descarga, int intentos) {
        return new SepomexImportRunner(importService, descargaService, repositorio, estado, archivo, descarga, intentos, 0);
    }

    @Test
    @DisplayName("Con el catálogo ya cargado no hace nada")
    void yaCargado() {
        when(repositorio.count()).thenReturn(159591L);

        runner("", true, 3).run(new DefaultApplicationArguments());

        verifyNoInteractions(importService, descargaService);
        assertThat(estado.enCurso()).isFalse();
    }

    @Test
    @DisplayName("Sin origen (descarga deshabilitada y sin archivo) avisa y no intenta cargar")
    void sinOrigen() {
        when(repositorio.count()).thenReturn(0L);

        runner("", false, 3).run(new DefaultApplicationArguments());

        verifyNoInteractions(importService);
        assertThat(estado.enCurso()).isFalse();
    }

    @Test
    @DisplayName("Si la consulta inicial falla, no rompe el arranque")
    void errorAlContar() {
        when(repositorio.count()).thenThrow(new IllegalStateException("sin base"));

        runner("", true, 3).run(new DefaultApplicationArguments());

        verifyNoInteractions(importService);
    }

    @Test
    @DisplayName("Carga el catálogo descargándolo a la primera")
    void cargaDescargando() {
        when(importService.importarSiVacia(any())).thenReturn(159591);

        assertThat(runner("", true, 3).cargarConReintentos()).isTrue();

        verify(importService, times(1)).importarSiVacia(any());
        assertThat(estado.enCurso()).isFalse();
    }

    @Test
    @DisplayName("Reintenta tras un fallo y termina cuando carga")
    void reintenta() {
        when(importService.importarSiVacia(any()))
                .thenThrow(new IllegalStateException("sin red"))
                .thenThrow(new IllegalStateException("sin red"))
                .thenReturn(159591);

        assertThat(runner("", true, 3).cargarConReintentos()).isTrue();

        verify(importService, times(3)).importarSiVacia(any());
    }

    @Test
    @DisplayName("Si agota los intentos termina sin lanzar error y libera el estado de carga")
    void agotaIntentos() {
        when(importService.importarSiVacia(any())).thenThrow(new IllegalStateException("sin red"));

        assertThat(runner("", true, 2).cargarConReintentos()).isFalse();

        verify(importService, times(2)).importarSiVacia(any());
        assertThat(estado.enCurso()).isFalse();
    }

    @Test
    @DisplayName("Si otra instancia ya cargó el catálogo lo da por bueno")
    void omitido() {
        when(importService.importarSiVacia(any())).thenReturn(SepomexImportService.OMITIDO);

        assertThat(runner("", true, 3).cargarConReintentos()).isTrue();
    }

    @Test
    @DisplayName("Con un archivo local legible usa el archivo en lugar de descargar")
    void usaArchivoLocal(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        java.nio.file.Path archivo = dir.resolve("CPdescarga.txt");
        java.nio.file.Files.writeString(archivo, "d_codigo|d_asenta|D_mnpio|d_estado\n", java.nio.charset.StandardCharsets.ISO_8859_1);
        when(importService.importarSiVacia(any())).thenAnswer(inv -> {
            try (var lector = ((SepomexImportService.OrigenCatalogo) inv.getArgument(0)).abrir()) {
                assertThat(lector.readLine()).startsWith("d_codigo");
            }
            return 1;
        });

        assertThat(runner(archivo.toString(), false, 1).cargarConReintentos()).isTrue();

        verifyNoInteractions(descargaService);
    }
}

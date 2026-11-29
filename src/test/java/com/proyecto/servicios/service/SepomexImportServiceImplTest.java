package com.proyecto.servicios.service;

import com.proyecto.servicios.entity.catalogo.CodigoPostal;
import com.proyecto.servicios.exception.ValidacionNegocioException;
import com.proyecto.servicios.repositorys.catalogo.CodigoPostalRepository;
import com.proyecto.servicios.service.Impl.SepomexImportServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.BufferedReader;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SepomexImportServiceImplTest {

    @Mock private CodigoPostalRepository codigoPostalRepository;
    @InjectMocks private SepomexImportServiceImpl service;

    private static final String ARCHIVO = String.join("\n",
            "El Catálogo Nacional de Códigos Postales, es elaborado por Correos de México...",
            "d_codigo|d_asenta|d_tipo_asenta|D_mnpio|d_estado|d_ciudad|d_CP|c_estado|c_oficina|c_CP|c_tipo_asenta|c_mnpio|id_asenta_cpcons|d_zona|c_cve_ciudad",
            "03100|Del Valle Centro|Colonia|Benito Juárez|Ciudad de México|Ciudad de México|03101|09|03101||09|014|0001|Urbano|03",
            "03100|Del Valle Norte|Colonia|Benito Juárez|Ciudad de México|Ciudad de México|03101|09|03101||09|014|0002|Urbano|03",
            "",
            "ABCDE|Registro inválido|Colonia|X|Y||||||||||",
            "20000|Zona Centro|Colonia|Aguascalientes|Aguascalientes||20001|01|20001||09|001|0001|Urbano|");

    @Test
    @DisplayName("Importa el formato oficial de SEPOMEX localizando columnas por encabezado")
    @SuppressWarnings("unchecked")
    void importaFormatoOficial() {
        int total = service.importar(new BufferedReader(new StringReader(ARCHIVO)));

        assertThat(total).isEqualTo(3);
        ArgumentCaptor<List<CodigoPostal>> captor = ArgumentCaptor.forClass(List.class);
        verify(codigoPostalRepository).saveAll(captor.capture());
        CodigoPostal primero = captor.getValue().get(0);
        assertThat(primero.getCodigoPostal()).isEqualTo("03100");
        assertThat(primero.getAsentamiento()).isEqualTo("Del Valle Centro");
        assertThat(primero.getMunicipio()).isEqualTo("Benito Juárez");
        assertThat(primero.getEstado()).isEqualTo("Ciudad de México");
        assertThat(primero.getCiudad()).isEqualTo("Ciudad de México");
        assertThat(primero.getZona()).isEqualTo("Urbano");
        assertThat(primero.getIdAsentamiento()).isEqualTo("0001");
        assertThat(captor.getValue().get(2).getCiudad()).isNull();
    }

    @Test
    @DisplayName("Rechaza archivos sin el encabezado oficial o sin columnas obligatorias")
    void rechazaArchivoSinEncabezado() {
        assertThatThrownBy(() -> service.importar(new BufferedReader(new StringReader("hola|mundo\n1|2"))))
                .isInstanceOf(ValidacionNegocioException.class)
                .hasMessageContaining("encabezado oficial");
        assertThatThrownBy(() -> service.importar(new BufferedReader(new StringReader("d_codigo|d_asenta\n03100|X"))))
                .hasMessageContaining("d_mnpio");
        verify(codigoPostalRepository, never()).saveAll(anyList());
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
}

package com.proyecto.servicios.service;

import com.proyecto.servicios.dto.ClavesIdentidadRequestDTO;
import com.proyecto.servicios.dto.ClavesIdentidadResponseDTO;
import com.proyecto.servicios.exception.ValidacionNegocioException;
import com.proyecto.servicios.service.Impl.ClaveIdentidadServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class ClaveIdentidadServiceImplTest {

    private final ClaveIdentidadServiceImpl service = new ClaveIdentidadServiceImpl();

    private static ClavesIdentidadRequestDTO datos(String nombre, String paterno, String materno,
                                                   LocalDate fecha, String sexo, String entidad) {
        return ClavesIdentidadRequestDTO.builder()
                .nombre(nombre).apellidoPaterno(paterno).apellidoMaterno(materno)
                .fechaNacimiento(fecha).sexo(sexo).entidadNacimiento(entidad).build();
    }

    @Test
    @DisplayName("RFC: reproduce el ejemplo publicado por el SAT (Emma Gómez Díaz, 31/12/1956 -> GODE561231GR8)")
    void rfcEjemploSat() {
        String rfc = service.calcularRfc(datos("Emma", "Gómez", "Díaz", LocalDate.of(1956, 12, 31), "F", "DF"));
        assertThat(rfc).isEqualTo("GODE561231GR8");
    }

    @Test
    @DisplayName("CURP: posiciones 1-16 derivadas de los datos, homonimia por defecto y dígito verificador")
    void curpCalculada() {
        String curp = service.calcularCurp(datos("Juan", "Pérez", "López", LocalDate.of(1990, 5, 15), "M", "DF"));
        assertThat(curp).isEqualTo("PELJ900515HDFRPN07");

        String curpMujer = service.calcularCurp(datos("Emma", "Gómez", "Díaz", LocalDate.of(1956, 12, 31), "F", "DF"));
        assertThat(curpMujer).isEqualTo("GODE561231MDFMZM01");
    }

    @Test
    @DisplayName("CURP: nombre compuesto con MARÍA usa el segundo nombre; nacidos desde 2000 usan homonimia 'A'")
    void curpNombreCompuestoYSiglo() {
        ClavesIdentidadRequestDTO d = datos("María", "Hernández", "López", LocalDate.of(1985, 1, 1), "F", "JC");
        d.setSegundoNombre("Guadalupe");
        assertThat(service.calcularCurp(d)).startsWith("HELG850101MJCRPD");

        String curp2000 = service.calcularCurp(datos("Ana", "Ruiz", "Soto", LocalDate.of(2001, 2, 3), "F", "NL"));
        assertThat(curp2000.charAt(16)).isEqualTo('A');
    }

    @Test
    @DisplayName("CURP y RFC: palabras altisonantes se corrigen con X")
    void palabrasAltisonantes() {
        // BUEY -> CURP sustituye la segunda letra, RFC la cuarta
        ClavesIdentidadRequestDTO d = datos("Yolanda", "Buendía", "Escobar", LocalDate.of(1990, 1, 1), "F", "DF");
        assertThat(service.calcularCurp(d)).startsWith("BXEY");
        assertThat(service.calcularRfc(d)).startsWith("BUEX");
    }

    @Test
    @DisplayName("Partículas (DE, LA, DEL...) se omiten y Ñ se reemplaza por X en la CURP")
    void particulasYEnie() {
        String curp = service.calcularCurp(datos("Ñeri", "De la Cruz", "Peña", LocalDate.of(1992, 7, 8), "M", "OC"));
        assertThat(curp).startsWith("CUPX920708HOC");
    }

    @Test
    @DisplayName("calcular() nunca presenta las claves como validadas oficialmente")
    void calcularNoEsOficial() {
        ClavesIdentidadResponseDTO r = service.calcular(datos("Juan", "Pérez", "López", LocalDate.of(1990, 5, 15), "M", "DF"));
        assertThat(r.isValidadaOficialmente()).isFalse();
        assertThat(r.getOrigen()).isEqualTo(ClavesIdentidadResponseDTO.ORIGEN_CALCULADA);
        assertThat(r.getAdvertencia()).contains("No han sido validadas");
        assertThat(r.getCurp()).hasSize(18);
        assertThat(r.getRfc()).hasSize(13);
    }

    @Test
    @DisplayName("Coherencia: acepta claves calculadas y rechaza claves que no corresponden a los datos")
    void validarCoherencia() {
        ClavesIdentidadRequestDTO d = datos("Juan", "Pérez", "López", LocalDate.of(1990, 5, 15), "M", "DF");
        String curp = service.calcularCurp(d);
        String rfc = service.calcularRfc(d);

        assertDoesNotThrow(() -> service.validarCoherencia(curp.toLowerCase(), rfc, d));

        // Cambia un dato de origen: la clave anterior deja de ser válida
        ClavesIdentidadRequestDTO otraFecha = datos("Juan", "Pérez", "López", LocalDate.of(1990, 5, 16), "M", "DF");
        assertThatThrownBy(() -> service.validarCoherencia(curp, rfc, otraFecha))
                .isInstanceOf(ValidacionNegocioException.class)
                .hasMessageContaining("CURP no corresponde");

        String curpDigitoMalo = curp.substring(0, 17) + (curp.charAt(17) == '0' ? '1' : '0');
        assertThatThrownBy(() -> service.validarCoherencia(curpDigitoMalo, rfc, d))
                .hasMessageContaining("dígito verificador de la CURP");

        assertThatThrownBy(() -> service.validarCoherencia(curp, "XXXX900515AB1", d))
                .hasMessageContaining("RFC no corresponde");

        String rfcDigitoMalo = rfc.substring(0, 12) + (rfc.charAt(12) == '0' ? '1' : '0');
        assertThatThrownBy(() -> service.validarCoherencia(curp, rfcDigitoMalo, d))
                .hasMessageContaining("dígito verificador del RFC");
    }

    @Test
    @DisplayName("Sexo X y entidad inválida")
    void sexoXYEntidadInvalida() {
        String curp = service.calcularCurp(datos("Alex", "Pardo", "Nava", LocalDate.of(2005, 3, 20), "X", "NL"));
        assertThat(curp.charAt(10)).isEqualTo('X');

        assertThatThrownBy(() -> service.calcularCurp(datos("Alex", "Pardo", "Nava", LocalDate.of(2005, 3, 20), "X", "ZZ")))
                .isInstanceOf(ValidacionNegocioException.class);
        assertThatThrownBy(() -> service.calcularCurp(datos("Alex", "Pardo", "Nava", LocalDate.of(2005, 3, 20), "Q", "NL")))
                .isInstanceOf(ValidacionNegocioException.class);
    }

    @Test
    @DisplayName("No calcula si faltan datos de origen")
    void datosIncompletos() {
        assertThatThrownBy(() -> service.calcularCurp(datos("", "Pérez", "López", LocalDate.of(1990, 5, 15), "M", "DF")))
                .isInstanceOf(ValidacionNegocioException.class);
        assertThatThrownBy(() -> service.calcularRfc(datos("Juan", "Pérez", "López", null, "M", "DF")))
                .isInstanceOf(ValidacionNegocioException.class);
        assertThatThrownBy(() -> service.calcularRfc(null)).isInstanceOf(ValidacionNegocioException.class);
    }
}

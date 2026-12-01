package com.proyecto.servicios.service;

import com.proyecto.servicios.dto.catalogo.CodigoPostalResponseDTO;
import com.proyecto.servicios.entity.catalogo.CatalogoProfesion;
import com.proyecto.servicios.entity.catalogo.CodigoPostal;
import com.proyecto.servicios.entity.catalogo.RangoSalarial;
import com.proyecto.servicios.exception.CodigoPostalNoEncontradoException;
import com.proyecto.servicios.exception.IntegracionNoDisponibleException;
import com.proyecto.servicios.exception.ValidacionNegocioException;
import com.proyecto.servicios.repositorys.catalogo.CatalogoProfesionRepository;
import com.proyecto.servicios.repositorys.catalogo.CodigoPostalRepository;
import com.proyecto.servicios.repositorys.catalogo.RangoSalarialRepository;
import com.proyecto.servicios.service.Impl.CatalogoServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CatalogoServiceImplTest {

    @Mock private CatalogoProfesionRepository profesionRepository;
    @Mock private RangoSalarialRepository rangoSalarialRepository;
    @Mock private CodigoPostalRepository codigoPostalRepository;
    @Mock private com.proyecto.servicios.repositorys.EstadoCivilRepository estadoCivilRepository;
    @Mock private com.proyecto.servicios.repositorys.catalogo.CatalogoMunicipioRepository municipioRepository;
    @Mock private SepomexCargaEstado cargaEstado;

    @InjectMocks private CatalogoServiceImpl service;

    private static CodigoPostal asentamiento(String colonia, String tipo) {
        return CodigoPostal.builder().codigoPostal("03100").asentamiento(colonia).tipoAsentamiento(tipo)
                .municipio("Benito Juárez").estado("Ciudad de México").ciudad("Ciudad de México").zona("Urbano").build();
    }

    @Test
    @DisplayName("Lista profesiones y rangos activos desde la base de datos (sin listas estáticas)")
    void listaCatalogos() {
        when(profesionRepository.findByActivoTrueOrderByOrdenAsc()).thenReturn(List.of(
                CatalogoProfesion.builder().clave("22").nombre("Investigadores y profesionistas en ciencias exactas")
                        .divisionClave("2").divisionNombre("Profesionistas y técnicos").fuente("INEGI SINCO 2019").build()));
        when(rangoSalarialRepository.findByActivoTrueOrderByOrdenAsc()).thenReturn(List.of(
                RangoSalarial.builder().clave("RS01").descripcion("Hasta $10,000.00 MXN")
                        .montoMinimo(new BigDecimal("0.01")).montoMaximo(new BigDecimal("10000.00")).build()));

        assertThat(service.listarProfesiones()).singleElement()
                .satisfies(p -> {
                    assertThat(p.getClave()).isEqualTo("22");
                    assertThat(p.getFuente()).isEqualTo("INEGI SINCO 2019");
                });
        assertThat(service.listarRangosSalariales()).singleElement()
                .satisfies(r -> assertThat(r.getMontoMaximo()).isEqualByComparingTo("10000.00"));
    }

    @Test
    @DisplayName("Estados civiles activos desde la base de datos")
    void estadosCiviles() {
        when(estadoCivilRepository.findByActivoTrueOrderByIdAsc()).thenReturn(List.of(
                com.proyecto.servicios.entity.EstadoCivil.builder().id(1L).descripcion("SOLTERO(A)").activo(true).build()));
        assertThat(service.listarEstadosCiviles()).singleElement()
                .satisfies(e -> assertThat(e.getDescripcion()).isEqualTo("SOLTERO(A)"));
    }

    @Test
    @DisplayName("Entidades federativas con claves RENAPO, incluida NE")
    void entidades() {
        assertThat(service.listarEntidadesFederativas()).hasSize(33)
                .anySatisfy(e -> assertThat(e.getClave()).isEqualTo("DF"))
                .anySatisfy(e -> assertThat(e.getClave()).isEqualTo("NE"));
    }

    @Test
    @DisplayName("CP encontrado: autocompleta estado, municipio y ciudad, y devuelve todas las colonias sin duplicar")
    void cpEncontrado() {
        when(codigoPostalRepository.count()).thenReturn(10L);
        when(codigoPostalRepository.findByCodigoPostalOrderByAsentamientoAsc("03100")).thenReturn(List.of(
                asentamiento("Del Valle Centro", "Colonia"),
                asentamiento("Del Valle Norte", "Colonia"),
                asentamiento("Del Valle Norte", "Colonia")));

        CodigoPostalResponseDTO r = service.consultarCodigoPostal(" 03100 ");

        assertThat(r.getEstado()).isEqualTo("Ciudad de México");
        assertThat(r.getMunicipio()).isEqualTo("Benito Juárez");
        assertThat(r.getCiudad()).isEqualTo("Ciudad de México");
        assertThat(r.getColonias()).extracting(CodigoPostalResponseDTO.ColoniaDTO::getNombre)
                .containsExactly("Del Valle Centro", "Del Valle Norte");
        assertThat(r.getFuente()).contains("SEPOMEX");
    }

    @Test
    @DisplayName("CP con formato inválido, inexistente o catálogo no cargado")
    void cpErrores() {
        assertThatThrownBy(() -> service.consultarCodigoPostal("0310")).isInstanceOf(ValidacionNegocioException.class);
        assertThatThrownBy(() -> service.consultarCodigoPostal(null)).isInstanceOf(ValidacionNegocioException.class);

        when(codigoPostalRepository.count()).thenReturn(0L);
        assertThatThrownBy(() -> service.consultarCodigoPostal("03100")).isInstanceOf(IntegracionNoDisponibleException.class);

        when(codigoPostalRepository.count()).thenReturn(5L);
        when(codigoPostalRepository.findByCodigoPostalOrderByAsentamientoAsc("99999")).thenReturn(List.of());
        assertThatThrownBy(() -> service.consultarCodigoPostal("99999"))
                .isInstanceOf(CodigoPostalNoEncontradoException.class)
                .hasMessageContaining("no existe");
    }

    @Test
    @DisplayName("Profesión y rango salarial deben existir en el catálogo")
    void obtenerProfesionYRango() {
        CatalogoProfesion profesion = CatalogoProfesion.builder().clave("23").nombre("Profesores y especialistas en docencia").build();
        when(profesionRepository.findByClaveAndActivoTrue("23")).thenReturn(Optional.of(profesion));
        when(profesionRepository.findByClaveAndActivoTrue("00")).thenReturn(Optional.empty());
        RangoSalarial rango = RangoSalarial.builder().clave("RS02").build();
        when(rangoSalarialRepository.findByClaveAndActivoTrue("RS02")).thenReturn(Optional.of(rango));
        when(rangoSalarialRepository.findByClaveAndActivoTrue("RS99")).thenReturn(Optional.empty());

        assertThat(service.obtenerProfesion(" 23 ")).isSameAs(profesion);
        assertThat(service.obtenerRangoSalarial("RS02")).isSameAs(rango);
        assertThatThrownBy(() -> service.obtenerProfesion("00")).hasMessageContaining("no existe");
        assertThatThrownBy(() -> service.obtenerProfesion(" ")).hasMessageContaining("obligatoria");
        assertThatThrownBy(() -> service.obtenerRangoSalarial("RS99")).hasMessageContaining("no es una opción permitida");
        assertThatThrownBy(() -> service.obtenerRangoSalarial(null)).hasMessageContaining("obligatorio");
    }

    @Test
    @DisplayName("Rango salarial: límites inclusivos y rango abierto")
    void rangoContiene() {
        RangoSalarial cerrado = RangoSalarial.builder().montoMinimo(new BigDecimal("10000.01")).montoMaximo(new BigDecimal("20000.00")).build();
        RangoSalarial abierto = RangoSalarial.builder().montoMinimo(new BigDecimal("80000.01")).build();

        assertThat(cerrado.contiene(new BigDecimal("10000.01"))).isTrue();
        assertThat(cerrado.contiene(new BigDecimal("20000.00"))).isTrue();
        assertThat(cerrado.contiene(new BigDecimal("20000.01"))).isFalse();
        assertThat(cerrado.contiene(null)).isFalse();
        assertThat(abierto.contiene(new BigDecimal("1000000"))).isTrue();
    }

    private static com.proyecto.servicios.entity.catalogo.CatalogoMunicipio municipio(String ent, String clave, String nombre) {
        return com.proyecto.servicios.entity.catalogo.CatalogoMunicipio.builder()
                .claveEntidad(ent).claveInegi(clave).nombre(nombre).build();
    }

    @Test
    @DisplayName("Municipios: solo los de la entidad elegida, con clave INEGI; entidad inválida o extranjero se rechaza")
    void listarMunicipios() {
        when(municipioRepository.findByClaveEntidadOrderByNombreAsc("DF")).thenReturn(List.of(
                municipio("DF", "09014", "Benito Juárez"), municipio("DF", "09003", "Coyoacán")));

        var lista = service.listarMunicipios("df");

        assertThat(lista).extracting("nombre").containsExactly("Benito Juárez", "Coyoacán");
        assertThat(lista).extracting("clave").containsExactly("09014", "09003");
        verify(municipioRepository).findByClaveEntidadOrderByNombreAsc("DF");
        assertThatThrownBy(() -> service.listarMunicipios("NE")).isInstanceOf(ValidacionNegocioException.class);
        assertThatThrownBy(() -> service.listarMunicipios("XX")).isInstanceOf(ValidacionNegocioException.class);
        assertThatThrownBy(() -> service.listarMunicipios(null)).isInstanceOf(ValidacionNegocioException.class);
    }

    @Test
    @DisplayName("Estado y municipio: acepta la relación correcta (sin importar acentos) y rechaza municipios de otro estado")
    void validarEstadoMunicipio() {
        when(municipioRepository.existsByClaveEntidad("DF")).thenReturn(true);
        when(municipioRepository.findByClaveEntidadOrderByNombreAsc("DF")).thenReturn(List.of(
                municipio("DF", "09014", "Benito Juárez"), municipio("DF", "09003", "Coyoacán")));

        service.validarEstadoMunicipio("Ciudad de México", "Benito Juárez");
        service.validarEstadoMunicipio("ciudad de mexico", " benito  juarez ");
        assertThatThrownBy(() -> service.validarEstadoMunicipio("Ciudad de México", "Guadalajara"))
                .isInstanceOf(ValidacionNegocioException.class).hasMessageContaining("no pertenece al estado de Ciudad de México");
        assertThatThrownBy(() -> service.validarEstadoMunicipio("Narnia", "Benito Juárez"))
                .isInstanceOf(ValidacionNegocioException.class).hasMessageContaining("catálogo de entidades");
        assertThatThrownBy(() -> service.validarEstadoMunicipio(null, "Benito Juárez"))
                .isInstanceOf(ValidacionNegocioException.class);

        // Sin catálogo de municipios para la entidad se acepta lo capturado
        when(municipioRepository.existsByClaveEntidad("JC")).thenReturn(false);
        service.validarEstadoMunicipio("Jalisco", "Cualquiera");
    }

    @Test
    @DisplayName("Mientras el catálogo se carga por primera vez, el mensaje lo explica y sugiere la alternativa")
    void mensajeMientrasSeCarga() {
        when(codigoPostalRepository.count()).thenReturn(0L);
        when(cargaEstado.enCurso()).thenReturn(true, false);

        assertThatThrownBy(() -> service.consultarCodigoPostal("03100"))
                .isInstanceOf(IntegracionNoDisponibleException.class)
                .hasMessageContaining("se está cargando por primera vez")
                .hasMessageContaining("selecciona el estado y el municipio");
        assertThatThrownBy(() -> service.consultarCodigoPostal("03100"))
                .isInstanceOf(IntegracionNoDisponibleException.class)
                .hasMessageContaining("no está cargado");
    }
}

package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.dto.catalogo.CodigoPostalResponseDTO;
import com.proyecto.servicios.dto.catalogo.EntidadFederativaDTO;
import com.proyecto.servicios.dto.catalogo.MunicipioDTO;
import com.proyecto.servicios.dto.catalogo.ProfesionDTO;
import com.proyecto.servicios.dto.catalogo.RangoSalarialDTO;
import com.proyecto.servicios.entity.catalogo.CatalogoProfesion;
import com.proyecto.servicios.entity.catalogo.CodigoPostal;
import com.proyecto.servicios.entity.catalogo.RangoSalarial;
import com.proyecto.servicios.enums.EntidadFederativa;
import com.proyecto.servicios.exception.CodigoPostalNoEncontradoException;
import com.proyecto.servicios.exception.IntegracionNoDisponibleException;
import com.proyecto.servicios.exception.ValidacionNegocioException;
import com.proyecto.servicios.repositorys.catalogo.CatalogoMunicipioRepository;
import com.proyecto.servicios.repositorys.catalogo.CatalogoProfesionRepository;
import com.proyecto.servicios.repositorys.catalogo.CodigoPostalRepository;
import com.proyecto.servicios.repositorys.catalogo.RangoSalarialRepository;
import com.proyecto.servicios.service.CatalogoService;
import com.proyecto.servicios.service.SepomexCargaEstado;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Catálogos del registro de clientes. Todos los catálogos se leen de la base de datos (o del enum RENAPO
 * para entidades), de modo que el frontend nunca mantiene listas estáticas propias.
 */
@Service
@RequiredArgsConstructor
public class CatalogoServiceImpl implements CatalogoService {

    static final String FUENTE_SEPOMEX = "SEPOMEX - Catálogo Nacional de Códigos Postales (Correos de México)";

    private final CatalogoProfesionRepository profesionRepository;
    private final RangoSalarialRepository rangoSalarialRepository;
    private final CodigoPostalRepository codigoPostalRepository;
    private final com.proyecto.servicios.repositorys.EstadoCivilRepository estadoCivilRepository;
    private final CatalogoMunicipioRepository municipioRepository;
    private final SepomexCargaEstado cargaEstado;

    @Override
    @Transactional(readOnly = true)
    public List<ProfesionDTO> listarProfesiones() {
        return profesionRepository.findByActivoTrueOrderByOrdenAsc().stream()
                .map(p -> ProfesionDTO.builder()
                        .clave(p.getClave())
                        .nombre(p.getNombre())
                        .divisionClave(p.getDivisionClave())
                        .divisionNombre(p.getDivisionNombre())
                        .fuente(p.getFuente())
                        .build())
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<RangoSalarialDTO> listarRangosSalariales() {
        return rangoSalarialRepository.findByActivoTrueOrderByOrdenAsc().stream()
                .map(r -> RangoSalarialDTO.builder()
                        .clave(r.getClave())
                        .descripcion(r.getDescripcion())
                        .montoMinimo(r.getMontoMinimo())
                        .montoMaximo(r.getMontoMaximo())
                        .build())
                .toList();
    }

    @Override
    public List<EntidadFederativaDTO> listarEntidadesFederativas() {
        return Arrays.stream(EntidadFederativa.values())
                .map(e -> EntidadFederativaDTO.builder().clave(e.name()).nombre(e.getNombre()).build())
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<com.proyecto.servicios.dto.EstadoCivilDTO> listarEstadosCiviles() {
        return estadoCivilRepository.findByActivoTrueOrderByIdAsc().stream()
                .map(e -> com.proyecto.servicios.dto.EstadoCivilDTO.builder()
                        .id(e.getId()).descripcion(e.getDescripcion()).activo(e.getActivo()).build())
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public CodigoPostalResponseDTO consultarCodigoPostal(String codigoPostal) {
        String cp = codigoPostal == null ? "" : codigoPostal.trim();
        if (!cp.matches("^\\d{5}$")) {
            throw new ValidacionNegocioException("El código postal debe contener exactamente 5 dígitos numéricos.");
        }
        if (!catalogoCodigosPostalesCargado()) {
            throw new IntegracionNoDisponibleException(cargaEstado != null && cargaEstado.enCurso()
                    ? "El catálogo de códigos postales se está cargando por primera vez (tarda un par de minutos). "
                    + "Intenta de nuevo en un momento o selecciona el estado y el municipio de la lista."
                    : "El catálogo de códigos postales de SEPOMEX no está cargado en el sistema. Seleccione el estado y el municipio de la lista.");
        }

        List<CodigoPostal> asentamientos = codigoPostalRepository.findByCodigoPostalOrderByAsentamientoAsc(cp);
        if (asentamientos.isEmpty()) {
            throw new CodigoPostalNoEncontradoException("El código postal " + cp + " no existe en el catálogo de SEPOMEX.");
        }

        CodigoPostal primero = asentamientos.get(0);
        Map<String, CodigoPostalResponseDTO.ColoniaDTO> colonias = new LinkedHashMap<>();
        for (CodigoPostal a : asentamientos) {
            colonias.putIfAbsent(a.getAsentamiento(), CodigoPostalResponseDTO.ColoniaDTO.builder()
                    .nombre(a.getAsentamiento())
                    .tipoAsentamiento(a.getTipoAsentamiento())
                    .zona(a.getZona())
                    .build());
        }

        return CodigoPostalResponseDTO.builder()
                .codigoPostal(cp)
                .estado(primero.getEstado())
                .municipio(primero.getMunicipio())
                .ciudad(primero.getCiudad())
                .colonias(List.copyOf(colonias.values()))
                .fuente(FUENTE_SEPOMEX)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean catalogoCodigosPostalesCargado() {
        return codigoPostalRepository.count() > 0;
    }

    @Override
    @Transactional(readOnly = true)
    public List<MunicipioDTO> listarMunicipios(String claveEntidad) {
        EntidadFederativa entidad = EntidadFederativa.desdeClave(claveEntidad)
                .filter(e -> e != EntidadFederativa.NE)
                .orElseThrow(() -> new ValidacionNegocioException("Seleccione un estado válido del catálogo de entidades federativas."));
        return municipioRepository.findByClaveEntidadOrderByNombreAsc(entidad.name()).stream()
                .map(m -> MunicipioDTO.builder().clave(m.getClaveInegi()).nombre(m.getNombre()).build())
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public void validarEstadoMunicipio(String estado, String municipio) {
        EntidadFederativa entidad = Arrays.stream(EntidadFederativa.values())
                .filter(e -> e != EntidadFederativa.NE && normalizar(e.getNombre()).equals(normalizar(estado)))
                .findFirst()
                .orElseThrow(() -> new ValidacionNegocioException("Seleccione el estado del catálogo de entidades federativas."));
        if (!municipioRepository.existsByClaveEntidad(entidad.name())) {
            return; // Sin catálogo de municipios para la entidad: se acepta lo capturado.
        }
        boolean pertenece = municipioRepository.findByClaveEntidadOrderByNombreAsc(entidad.name()).stream()
                .anyMatch(m -> normalizar(m.getNombre()).equals(normalizar(municipio)));
        if (!pertenece) {
            throw new ValidacionNegocioException("El municipio seleccionado no pertenece al estado de " + entidad.getNombre() + ".");
        }
    }

    private static String normalizar(String texto) {
        if (texto == null) {
            return "";
        }
        return java.text.Normalizer.normalize(texto.trim(), java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("\\s+", " ")
                .toLowerCase(java.util.Locale.ROOT);
    }

    @Override
    @Transactional(readOnly = true)
    public CatalogoProfesion obtenerProfesion(String clave) {
        if (clave == null || clave.isBlank()) {
            throw new ValidacionNegocioException("La profesión es obligatoria. Seleccione una opción del catálogo.");
        }
        return profesionRepository.findByClaveAndActivoTrue(clave.trim())
                .orElseThrow(() -> new ValidacionNegocioException("La profesión seleccionada no existe en el catálogo."));
    }

    @Override
    @Transactional(readOnly = true)
    public RangoSalarial obtenerRangoSalarial(String clave) {
        if (clave == null || clave.isBlank()) {
            throw new ValidacionNegocioException("El rango salarial es obligatorio. Seleccione una opción del tabulador.");
        }
        return rangoSalarialRepository.findByClaveAndActivoTrue(clave.trim())
                .orElseThrow(() -> new ValidacionNegocioException("El rango salarial seleccionado no es una opción permitida."));
    }
}

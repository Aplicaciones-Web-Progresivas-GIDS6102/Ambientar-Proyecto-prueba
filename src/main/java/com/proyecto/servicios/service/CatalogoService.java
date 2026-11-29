package com.proyecto.servicios.service;

import com.proyecto.servicios.dto.catalogo.CodigoPostalResponseDTO;
import com.proyecto.servicios.dto.catalogo.EntidadFederativaDTO;
import com.proyecto.servicios.dto.catalogo.ProfesionDTO;
import com.proyecto.servicios.dto.catalogo.RangoSalarialDTO;
import com.proyecto.servicios.entity.catalogo.CatalogoProfesion;
import com.proyecto.servicios.entity.catalogo.RangoSalarial;

import java.util.List;

/**
 * Catálogos del registro de clientes: profesiones (INEGI SINCO 2019), tabulador salarial,
 * entidades federativas (RENAPO) y códigos postales (SEPOMEX).
 */
public interface CatalogoService {

    List<ProfesionDTO> listarProfesiones();

    List<RangoSalarialDTO> listarRangosSalariales();

    List<EntidadFederativaDTO> listarEntidadesFederativas();

    List<com.proyecto.servicios.dto.EstadoCivilDTO> listarEstadosCiviles();

    CodigoPostalResponseDTO consultarCodigoPostal(String codigoPostal);

    boolean catalogoCodigosPostalesCargado();

    CatalogoProfesion obtenerProfesion(String clave);

    RangoSalarial obtenerRangoSalarial(String clave);
}

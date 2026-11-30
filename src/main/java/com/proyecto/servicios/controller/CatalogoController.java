package com.proyecto.servicios.controller;

import com.proyecto.servicios.dto.ClavesIdentidadRequestDTO;
import com.proyecto.servicios.dto.catalogo.CodigoPostalConsultaRequestDTO;
import com.proyecto.servicios.dto.catalogo.MunicipiosConsultaRequestDTO;
import com.proyecto.servicios.model.GenericResponse;
import com.proyecto.servicios.service.CatalogoService;
import com.proyecto.servicios.service.ClaveIdentidadService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Catálogos públicos para el registro de clientes. Recepción de parámetros solo mediante Request DTO en el cuerpo.
 */
@RestController
@RequestMapping("/api/v1/catalogos")
@RequiredArgsConstructor
@Tag(name = "Catálogos de Registro", description = "Profesiones, tabulador salarial, entidades federativas, códigos postales y cálculo de CURP/RFC")
public class CatalogoController {

    private final CatalogoService catalogoService;
    private final ClaveIdentidadService claveIdentidadService;

    @Operation(summary = "Catálogo de profesiones", description = "Grupos principales del SINCO 2019 (INEGI).")
    @GetMapping(value = "/profesiones", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<GenericResponse> profesiones() {
        return ok("Catálogo de profesiones (INEGI SINCO 2019).", catalogoService.listarProfesiones());
    }

    @Operation(summary = "Tabulador de rangos salariales", description = "Rangos de ingreso mensual permitidos (MXN).")
    @GetMapping(value = "/rangos-salariales", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<GenericResponse> rangosSalariales() {
        return ok("Tabulador de rangos salariales.", catalogoService.listarRangosSalariales());
    }

    @Operation(summary = "Entidades federativas", description = "Claves RENAPO de entidad de nacimiento usadas en la CURP.")
    @GetMapping(value = "/entidades-federativas", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<GenericResponse> entidadesFederativas() {
        return ok("Entidades federativas (claves RENAPO).", catalogoService.listarEntidadesFederativas());
    }

    @Operation(summary = "Municipios de una entidad",
            description = "Municipios o alcaldías de la entidad federativa (claveEntidad RENAPO de dos letras), catálogo del INEGI. Alternativa cuando el código postal no se puede consultar.")
    @PostMapping(value = "/municipios/consulta", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<GenericResponse> municipios(@Valid @RequestBody MunicipiosConsultaRequestDTO request) {
        return ok("Municipios de la entidad (INEGI).", catalogoService.listarMunicipios(request.getClaveEntidad()));
    }

    @Operation(summary = "Estados civiles", description = "Catálogo de estados civiles registrado en la base de datos.")
    @GetMapping(value = "/estados-civiles", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<GenericResponse> estadosCiviles() {
        return ok("Catálogo de estados civiles.", catalogoService.listarEstadosCiviles());
    }

    @Operation(summary = "Consultar código postal", description = "Devuelve estado, municipio, ciudad y colonias del catálogo SEPOMEX. 404 si el CP no existe; 503 si el catálogo no está cargado.")
    @PostMapping(value = "/codigos-postales/consulta", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<GenericResponse> consultarCodigoPostal(@Valid @RequestBody CodigoPostalConsultaRequestDTO request) {
        return ok("Código postal encontrado.", catalogoService.consultarCodigoPostal(request.getCodigoPostal()));
    }

    @Operation(summary = "Calcular CURP y RFC", description = "Calcula CURP y RFC por algoritmo (RENAPO/SAT). El resultado NO está validado oficialmente.")
    @PostMapping(value = "/claves-identidad", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<GenericResponse> calcularClaves(@Valid @RequestBody ClavesIdentidadRequestDTO request) {
        return ok("Claves calculadas por algoritmo (no validadas oficialmente).", claveIdentidadService.calcular(request));
    }

    private static ResponseEntity<GenericResponse> ok(String mensaje, Object data) {
        return ResponseEntity.ok(GenericResponse.builder().codigo(0).mensaje(mensaje).data(data).build());
    }
}

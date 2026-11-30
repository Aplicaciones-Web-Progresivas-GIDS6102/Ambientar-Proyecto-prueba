package com.proyecto.servicios.repositorys.catalogo;

import com.proyecto.servicios.entity.catalogo.CatalogoMunicipio;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CatalogoMunicipioRepository extends JpaRepository<CatalogoMunicipio, Long> {

    List<CatalogoMunicipio> findByClaveEntidadOrderByNombreAsc(String claveEntidad);

    boolean existsByClaveEntidad(String claveEntidad);
}

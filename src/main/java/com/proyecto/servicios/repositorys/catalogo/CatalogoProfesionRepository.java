package com.proyecto.servicios.repositorys.catalogo;

import com.proyecto.servicios.entity.catalogo.CatalogoProfesion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CatalogoProfesionRepository extends JpaRepository<CatalogoProfesion, Long> {

    List<CatalogoProfesion> findByActivoTrueOrderByOrdenAsc();

    Optional<CatalogoProfesion> findByClaveAndActivoTrue(String clave);
}

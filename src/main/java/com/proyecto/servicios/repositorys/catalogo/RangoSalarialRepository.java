package com.proyecto.servicios.repositorys.catalogo;

import com.proyecto.servicios.entity.catalogo.RangoSalarial;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RangoSalarialRepository extends JpaRepository<RangoSalarial, Long> {

    List<RangoSalarial> findByActivoTrueOrderByOrdenAsc();

    Optional<RangoSalarial> findByClaveAndActivoTrue(String clave);
}

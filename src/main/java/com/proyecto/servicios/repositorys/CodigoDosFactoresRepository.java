package com.proyecto.servicios.repositorys;

import com.proyecto.servicios.entity.CodigoDosFactores;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface CodigoDosFactoresRepository extends JpaRepository<CodigoDosFactores, Long> {

    Optional<CodigoDosFactores> findFirstByUsuarioIdAndPropositoAndConsumidoFalseOrderByFechaCreacionDesc(
            Long usuarioId, CodigoDosFactores.Proposito proposito);

    List<CodigoDosFactores> findAllByUsuarioIdAndPropositoAndConsumidoFalse(
            Long usuarioId, CodigoDosFactores.Proposito proposito);

    long countByUsuarioIdAndFechaCreacionAfter(Long usuarioId, LocalDateTime desde);

    Optional<CodigoDosFactores> findFirstByUsuarioIdOrderByFechaCreacionDesc(Long usuarioId);
}

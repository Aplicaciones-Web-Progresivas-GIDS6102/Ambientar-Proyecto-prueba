package com.proyecto.servicios.repositorys.gestopago;

import com.proyecto.servicios.entity.gestopago.GestoPagoValidacionServicio;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface GestoPagoValidacionServicioRepository extends JpaRepository<GestoPagoValidacionServicio, Long> {

    Optional<GestoPagoValidacionServicio> findFirstByOrderByFechaConsultaDescIdDesc();
}

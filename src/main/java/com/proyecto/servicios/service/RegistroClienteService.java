package com.proyecto.servicios.service;

import com.proyecto.servicios.dto.RegistroClienteRequestDTO;
import com.proyecto.servicios.dto.RegistroClienteResponseDTO;

/**
 * Registro integral: cliente + domicilio + información laboral + cuenta + saldo + usuario en una transacción.
 */
public interface RegistroClienteService {

    RegistroClienteResponseDTO registrar(RegistroClienteRequestDTO request);

    /** True si el correo aún no pertenece a ningún cliente. Solo informa disponibilidad. */
    boolean correoDisponible(String correo);
}

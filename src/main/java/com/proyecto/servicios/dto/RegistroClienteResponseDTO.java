package com.proyecto.servicios.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Resultado del registro integral. Las claves CURP/RFC se informan como calculadas, no validadas oficialmente.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegistroClienteResponseDTO {
    private Long clienteId;
    private Long usuarioId;
    private String username;
    private String numeroCuenta;
    private BigDecimal saldoInicial;
    private String moneda;
    private String curp;
    private String rfc;
    private String origenClaves;
    private boolean clavesValidadasOficialmente;
    private String mensaje;
}

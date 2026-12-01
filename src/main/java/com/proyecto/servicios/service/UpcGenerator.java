package com.proyecto.servicios.service;

import com.proyecto.servicios.repositorys.gestopago.GestoPagoTransaccionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;

/**
 * Generador de identificadores únicos UPC (folio de la operación) para transacciones de GestoPago.
 * <ul>
 *   <li>Longitud fija de {@value #LONGITUD} caracteres en total: «GP» + {@value #LONGITUD_ALEATORIA} alfanuméricos.</li>
 *   <li>Mayúsculas y números, generados con SecureRandom (36^8 ≈ 2.8 billones de combinaciones).</li>
 *   <li>Unicidad garantizada: se revisa en base de datos y se reintenta ante una colisión.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class UpcGenerator {

    public static final int LONGITUD = 10;
    private static final String PREFIJO = "GP";
    private static final int LONGITUD_ALEATORIA = LONGITUD - PREFIJO.length();
    private static final String ALFANUMERICO = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final int MAX_INTENTOS = 20;

    private final GestoPagoTransaccionRepository transaccionRepository;
    private final SecureRandom secureRandom = new SecureRandom();

    /** Genera un UPC de 10 caracteres que no existe aún en la base de datos. Ejemplo: GP7K2M9QX4. */
    public String generarUpc() {
        for (int intento = 1; intento <= MAX_INTENTOS; intento++) {
            StringBuilder sb = new StringBuilder(PREFIJO);
            for (int i = 0; i < LONGITUD_ALEATORIA; i++) {
                sb.append(ALFANUMERICO.charAt(secureRandom.nextInt(ALFANUMERICO.length())));
            }
            String upc = sb.toString();
            if (!transaccionRepository.existsByUpc(upc)) {
                log.debug("UPC generado exitosamente: {}", upc);
                return upc;
            }
        }
        throw new IllegalStateException("No fue posible generar un folio UPC único. Intente de nuevo.");
    }
}

package com.proyecto.servicios.service;

import com.proyecto.servicios.repositorys.gestopago.GestoPagoTransaccionRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UpcGeneratorTest {

    @Mock
    private GestoPagoTransaccionRepository transaccionRepository;

    @InjectMocks
    private UpcGenerator upcGenerator;

    @Test
    @DisplayName("El UPC tiene exactamente 10 caracteres: GP + 8 alfanuméricos en mayúsculas")
    void generarUpc_Exitoso() {
        when(transaccionRepository.existsByUpc(anyString())).thenReturn(false);

        for (int i = 0; i < 200; i++) {
            String upc = upcGenerator.generarUpc();
            assertThat(upc).hasSize(10).startsWith("GP").matches("^GP[0-9A-Z]{8}$");
        }
    }

    @Test
    @DisplayName("Los UPC generados no se repiten")
    void generarUpc_NoSeRepite() {
        when(transaccionRepository.existsByUpc(anyString())).thenReturn(false);
        java.util.Set<String> vistos = new java.util.HashSet<>();
        for (int i = 0; i < 5000; i++) {
            assertThat(vistos.add(upcGenerator.generarUpc())).isTrue();
        }
    }

    @Test
    @DisplayName("Ante una colisión reintenta y sigue devolviendo 10 caracteres")
    void generarUpc_ConColision() {
        when(transaccionRepository.existsByUpc(anyString())).thenReturn(true, true, true, true, true, true, true, true, true, true, false);

        assertThat(upcGenerator.generarUpc()).hasSize(10).startsWith("GP");
    }

    @Test
    @DisplayName("Si todos los intentos colisionan, falla en lugar de alargar el folio")
    void generarUpc_AgotaIntentos() {
        when(transaccionRepository.existsByUpc(anyString())).thenReturn(true);

        assertThatThrownBy(() -> upcGenerator.generarUpc())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("folio UPC único");
    }
}

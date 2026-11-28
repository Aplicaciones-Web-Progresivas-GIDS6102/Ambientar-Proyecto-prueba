package com.proyecto.servicios.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Datos para vincular Google Authenticator: el QR a escanear y la clave para captura manual.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TotpConfiguracionResponseDTO {

    /** Clave Base32 para capturarla manualmente si no se puede escanear el QR. */
    private String secreto;
    private String otpauthUri;
    /** Imagen PNG del QR como data URI (data:image/png;base64,...). */
    private String qrBase64;
    private String emisor;
    private String cuenta;
    private boolean habilitado;
}

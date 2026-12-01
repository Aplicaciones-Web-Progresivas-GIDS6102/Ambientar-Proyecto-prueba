package com.proyecto.servicios.service;

import java.io.BufferedReader;
import java.io.IOException;

/**
 * Obtiene el Catálogo Nacional de Códigos Postales directamente de la fuente oficial (Correos de México).
 *
 * <p>El archivo trae la condición de uso «gratuita para uso particular; no se permite su comercialización ni su
 * distribución a terceros». Por eso no se incluye en el repositorio: cada instalación lo descarga por sí misma.
 */
public interface SepomexDescargaService {

    /** Descarga el catálogo (formato TXT de todo el país) y devuelve un lector en ISO-8859-1. El llamador debe cerrarlo. */
    BufferedReader abrirCatalogoOficial() throws IOException;
}

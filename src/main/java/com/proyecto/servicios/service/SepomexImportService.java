package com.proyecto.servicios.service;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Path;

/**
 * Importa el catálogo oficial de SEPOMEX (Correos de México, formato CPdescarga.txt) a la tabla codigos_postales.
 */
public interface SepomexImportService {

    /** Valor que devuelve {@link #importarSiVacia} cuando no se importó nada (ya había datos u otra instancia está cargando). */
    int OMITIDO = -1;

    /** Fuente del catálogo (archivo local o descarga oficial) que se abre solo si hace falta importar. */
    @FunctionalInterface
    interface OrigenCatalogo {
        BufferedReader abrir() throws IOException;
    }

    int importarArchivo(Path archivo);

    /** Importa todo el catálogo en una sola transacción: o queda completo o no queda nada. */
    int importar(BufferedReader lector);

    /**
     * Importa solo si la tabla está vacía. Usa un candado de la base de datos para que dos instancias de la aplicación
     * (p. ej. durante un despliegue) no carguen el catálogo al mismo tiempo.
     *
     * @return asentamientos cargados, o {@link #OMITIDO}
     */
    int importarSiVacia(OrigenCatalogo origen);
}

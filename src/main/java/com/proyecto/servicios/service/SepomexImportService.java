package com.proyecto.servicios.service;

import java.io.BufferedReader;
import java.nio.file.Path;

/**
 * Importa el archivo oficial CPdescarga.txt de SEPOMEX (Correos de México) a la tabla codigos_postales.
 */
public interface SepomexImportService {

    int importarArchivo(Path archivo);

    int importar(BufferedReader lector);
}

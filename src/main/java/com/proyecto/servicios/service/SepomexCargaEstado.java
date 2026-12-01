package com.proyecto.servicios.service;

import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicBoolean;

/** Indica si el catálogo de códigos postales se está cargando en este momento (para avisar al usuario con claridad). */
@Component
public class SepomexCargaEstado {

    private final AtomicBoolean enCurso = new AtomicBoolean(false);

    public void iniciar() {
        enCurso.set(true);
    }

    public void terminar() {
        enCurso.set(false);
    }

    public boolean enCurso() {
        return enCurso.get();
    }
}

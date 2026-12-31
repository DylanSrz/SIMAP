package com.simap.core.areas.application;

public final class NombreAreaDuplicadoException extends RuntimeException {

    public NombreAreaDuplicadoException(String nombre) {
        super("Ya existe un área con el nombre " + nombre);
    }
}

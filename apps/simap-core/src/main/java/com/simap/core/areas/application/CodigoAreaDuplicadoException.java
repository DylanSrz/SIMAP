package com.simap.core.areas.application;

public final class CodigoAreaDuplicadoException extends RuntimeException {

    public CodigoAreaDuplicadoException(String codigo) {
        super("Ya existe un área con el código " + codigo);
    }
}

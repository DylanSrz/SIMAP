package com.simap.core.areas.application;

public final class AreaNoEncontradaException extends RuntimeException {

    public AreaNoEncontradaException(long areaId) {
        super("No se encontró el área con identificador " + areaId);
    }
}

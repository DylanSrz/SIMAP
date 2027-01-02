package com.simap.core.areas.application;

public final class AreaPadreNoEncontradaException extends RuntimeException {

    public AreaPadreNoEncontradaException(long areaPadreId) {
        super("No se encontró el área padre con identificador " + areaPadreId);
    }
}

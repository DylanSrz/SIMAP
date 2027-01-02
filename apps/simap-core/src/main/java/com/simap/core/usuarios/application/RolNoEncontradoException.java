package com.simap.core.usuarios.application;

public final class RolNoEncontradoException extends RuntimeException {

    public RolNoEncontradoException(long rolId) {
        super("No se encontró el rol con identificador " + rolId);
    }
}

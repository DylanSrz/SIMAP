package com.simap.core.usuarios.domain;

public final class RolDeSistemaException extends IllegalStateException {

    RolDeSistemaException(Long rolId) {
        super("No se puede modificar ni eliminar el rol de sistema " + rolId);
    }
}

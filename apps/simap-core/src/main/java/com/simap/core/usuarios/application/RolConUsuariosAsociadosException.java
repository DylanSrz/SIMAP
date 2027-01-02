package com.simap.core.usuarios.application;

public final class RolConUsuariosAsociadosException extends IllegalStateException {

    public RolConUsuariosAsociadosException(long rolId) {
        super("El rol " + rolId + " tiene usuarios asociados");
    }
}

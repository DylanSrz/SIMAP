package com.simap.core.usuarios.application;

public final class RolConUsuariosAsociadosException extends IllegalStateException {

    public RolConUsuariosAsociadosException(long rolId) {
        super("No se puede eliminar el rol " + rolId + " porque tiene usuarios asociados");
    }
}

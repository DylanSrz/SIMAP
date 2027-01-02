package com.simap.core.usuarios.application;

public final class SinGestorActivoException extends IllegalStateException {

    SinGestorActivoException() {
        super("Debe quedar al menos un usuario activo con un rol activo y el permiso ROL_GESTIONAR");
    }
}

package com.simap.core.usuarios.application;

public final class NombreRolDuplicadoException extends RuntimeException {

    public NombreRolDuplicadoException(String nombre) {
        super("Ya existe un rol con el nombre " + nombre);
    }
}

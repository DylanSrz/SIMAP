package com.simap.core.usuarios.application;

@FunctionalInterface
public interface GeneradorHashContrasena {

    /**
     * Recibe la contraseña únicamente para generar el hash. Devuelve un hash apto para persistir o
     * lanza una excepción segura. La implementación debe excluir la contraseña de los logs y errores.
     */
    String generar(String contrasena);
}

package com.simap.core.usuarios.application;

public interface RepositorioAdministradorSemilla {

    /**
     * Busca cualquier usuario con el rol ADMINISTRADOR, con independencia de su correo y estado.
     */
    boolean existeAdministrador();

    /**
     * Comprueba la ausencia e inserta de forma atómica. Si ya hay un administrador, termina sin cambios.
     * Al insertar, asigna el rol ADMINISTRADOR por nombre y registra al usuario como activo desde ese momento.
     * Si falta el rol o falla la persistencia, propaga el error al llamador.
     */
    void crearActivoSiNoExiste(String nombreCompleto, String correo, String contrasenaHash);
}

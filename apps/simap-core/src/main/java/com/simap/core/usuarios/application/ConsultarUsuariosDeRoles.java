package com.simap.core.usuarios.application;

public interface ConsultarUsuariosDeRoles {

    /** Incluye usuarios activos e inactivos, con independencia del estado del rol. */
    boolean tieneUsuariosAsociados(long rolId);

    /** Busca usuarios activos asignados a roles activos que tengan el permiso indicado. */
    boolean existeUsuarioActivoConPermiso(String codigoPermiso);
}

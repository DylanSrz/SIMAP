package com.simap.core.usuarios.application;

import com.simap.core.usuarios.domain.Permiso;
import com.simap.core.usuarios.domain.Rol;

import java.util.List;
import java.util.Set;

public interface GestionarRoles {

    Rol consultar(long rolId);

    List<Rol> listar();

    List<Permiso> listarPermisos();

    Rol crear(String nombre, String descripcion, Set<String> permisos);

    Rol editar(long rolId, String nombre, String descripcion, boolean activo, Set<String> permisos);

    void eliminar(long rolId);
}

package com.simap.core.usuarios.application;

import com.simap.core.usuarios.domain.Rol;

import java.util.List;
import java.util.Optional;

public interface RepositorioRoles {

    Optional<Rol> buscarPorId(long rolId);

    /** Devuelve todos los roles con sus permisos, incluidos los inactivos. */
    List<Rol> listar();

    /** Compara con Rol.claveNombre sobre los nombres almacenados. Una exclusión nula considera todos los roles. */
    boolean existePorClaveNombre(String claveNombre, Long rolIdExcluido);

    /** Inserta el rol y sus permisos y devuelve el rol con su identificador asignado. */
    Rol guardarNuevo(Rol rol);

    /** Modifica nombre, descripción y estado, reemplaza los permisos y conserva las marcas del rol. */
    Rol actualizar(Rol rol);

    /** Elimina el rol y sus asignaciones de permisos. Las asociaciones de usuarios restringen el borrado. */
    void eliminar(long rolId);
}

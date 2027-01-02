package com.simap.core.usuarios.application;

import com.simap.core.usuarios.domain.Permiso;

import java.util.List;

public interface CatalogoPermisos {

    /** Lee el catálogo fijo sembrado por V2. */
    List<Permiso> listar();
}

package com.simap.core.usuarios.domain;

import java.util.Set;

public record IdentidadAutenticable(
        long usuarioId, boolean usuarioActivo, boolean rolActivo, String contrasenaHash, Set<String> permisos) {

    public IdentidadAutenticable {
        permisos = Set.copyOf(permisos);
    }

    public boolean habilitadaParaAutenticarse() {
        return usuarioActivo && rolActivo;
    }

    @Override
    public String toString() {
        return "IdentidadAutenticable[usuarioId=" + usuarioId + "]";
    }
}

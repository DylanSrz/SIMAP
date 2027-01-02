package com.simap.core.usuarios.domain;

public record Permiso(String codigo, String modulo, String descripcion) {

    public static final String ROL_GESTIONAR = "ROL_GESTIONAR";
}

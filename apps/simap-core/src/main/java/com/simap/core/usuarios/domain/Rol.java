package com.simap.core.usuarios.domain;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

public record Rol(Long id, String nombre, String descripcion, boolean esSistema, boolean esPlantilla,
                  boolean activo, Set<String> permisos) {

    private static final int LONGITUD_MAX_NOMBRE = 60;
    private static final Pattern ESPACIOS = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);

    /** Reconstruye el estado persistido. Los cambios pasan por crear o editar. */
    public Rol {
        if (id != null && id <= 0) {
            throw new IllegalArgumentException("El identificador del rol debe ser positivo");
        }
        Objects.requireNonNull(nombre, "Se requiere el nombre del rol");
        Objects.requireNonNull(descripcion, "Se requiere la descripción del rol");
        permisos = Set.copyOf(permisos);
    }

    public static Rol crear(String nombre, String descripcion, Set<String> permisos) {
        return definir(null, nombre, descripcion, false, true, permisos);
    }

    public Rol editar(String nombre, String descripcion, boolean activo, Set<String> permisos) {
        validarModificable();
        return definir(id, nombre, descripcion, esPlantilla, activo, permisos);
    }

    public void validarModificable() {
        if (esSistema) {
            throw new RolDeSistemaException(id);
        }
    }

    /** Aplica la misma comparación a nombres nuevos y persistidos. */
    public static String claveNombre(String nombre) {
        StringBuilder clave = new StringBuilder();
        normalizarEspacios(nombre).codePoints()
                .map(Character::toUpperCase)
                .map(Character::toLowerCase)
                .forEach(clave::appendCodePoint);
        return clave.toString();
    }

    private static Rol definir(Long id, String nombre, String descripcion, boolean esPlantilla,
                               boolean activo, Set<String> permisos) {
        String nombreNormalizado = nombre == null ? "" : normalizarEspacios(nombre);
        if (nombreNormalizado.isEmpty()) {
            throw new IllegalArgumentException("Se requiere el nombre del rol");
        }
        if (nombreNormalizado.codePointCount(0, nombreNormalizado.length()) > LONGITUD_MAX_NOMBRE) {
            throw new IllegalArgumentException("El nombre del rol no puede superar 60 caracteres");
        }
        validarTexto(nombreNormalizado, "El nombre del rol");
        if (descripcion == null) {
            throw new IllegalArgumentException("Se requiere la descripción del rol");
        }
        validarTexto(descripcion, "La descripción del rol");
        if (permisos == null || permisos.isEmpty()) {
            throw new IllegalArgumentException("El rol debe tener al menos un permiso");
        }
        if (permisos.stream().anyMatch(codigo -> codigo == null || codigo.isBlank())) {
            throw new IllegalArgumentException("Los códigos de permiso del rol son obligatorios");
        }
        return new Rol(id, nombreNormalizado, descripcion, false, esPlantilla, activo, permisos);
    }

    private static String normalizarEspacios(String nombre) {
        return ESPACIOS.matcher(nombre).replaceAll(" ").strip();
    }

    private static void validarTexto(String texto, String campo) {
        if (texto.indexOf('\0') >= 0 || !StandardCharsets.UTF_8.newEncoder().canEncode(texto)) {
            throw new IllegalArgumentException(campo + " debe ser representable en UTF-8 sin caracteres nulos");
        }
    }
}

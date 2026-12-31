package com.simap.core.areas.application;

import com.simap.core.areas.domain.Area;

import java.util.List;
import java.util.Optional;

/**
 * Acceso a áreas persistidas, incluidas las inactivas.
 */
public interface RepositorioAreas {

    /**
     * Inserta un área nueva y devuelve el área con la identidad asignada.
     * Comunica conflictos de nombre, código o padre mediante las excepciones de aplicación.
     */
    Area guardarNueva(Area area);

    Optional<Area> buscarPorId(long areaId);

    /** Devuelve todas las áreas persistidas, o una lista vacía cuando no hay registros. */
    List<Area> listar();

    /**
     * Compara el nombre normalizado sin distinguir mayúsculas y minúsculas.
     * La comparación incluye las áreas inactivas.
     */
    boolean existePorNombre(String nombre);

    /** Aplica la misma comparación de nombres excluyendo el área indicada. */
    boolean existePorNombreExcluyendoArea(String nombre, long areaId);

    /** Compara el código normalizado respetando mayúsculas y minúsculas. */
    boolean existePorCodigo(String codigo);

    /**
     * Modifica solo el nombre y devuelve el área actualizada, o un resultado vacío si ya no existe.
     * Comunica un conflicto de nombre mediante NombreAreaDuplicadoException.
     */
    Optional<Area> actualizarNombre(long areaId, String nombre);

    /**
     * Cambia el estado a inactivo y devuelve el área actualizada, o un resultado vacío si ya no existe.
     * La escritura debe coordinarse con el recuento de motores activos y con las operaciones que lo cambian.
     */
    Optional<Area> marcarInactiva(long areaId);
}

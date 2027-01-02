package com.simap.core.areas.application;

import com.simap.core.areas.domain.Area;

import java.util.List;

/**
 * Operaciones de gestión de áreas de la planta.
 */
public interface GestionarAreas {

    Area crear(String codigo, String nombre, String descripcion, Long areaPadreId);

    Area consultar(long areaId);

    /** Incluye áreas activas e inactivas en orden ascendente de identificador. */
    List<Area> listar();

    Area renombrar(long areaId, String nuevoNombre);

    Area desactivar(long areaId);
}

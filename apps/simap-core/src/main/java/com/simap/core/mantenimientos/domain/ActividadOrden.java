package com.simap.core.mantenimientos.domain;

import java.time.Instant;

public record ActividadOrden(
        Long catalogoActividadId,
        String descripcion,
        int ordenSecuencia,
        boolean completada,
        Instant completadaEn) {

    public ActividadOrden {
        if (descripcion == null || descripcion.isBlank()) {
            throw new IllegalArgumentException("Se requiere la descripción de la actividad");
        }
        if (ordenSecuencia < 1) {
            throw new IllegalArgumentException("El orden de secuencia de la actividad debe ser mayor o igual a 1");
        }
        if (!completada && completadaEn != null) {
            throw new IllegalArgumentException("Una actividad no completada no puede tener fecha de finalización");
        }
        descripcion = descripcion.trim();
    }

    public static ActividadOrden pendiente(Long catalogoActividadId, String descripcion, int ordenSecuencia) {
        return new ActividadOrden(catalogoActividadId, descripcion, ordenSecuencia, false, null);
    }

    public ActividadOrden completar(Instant en) {
        if (en == null) {
            throw new IllegalArgumentException("Se requiere la fecha y hora en que se completó la actividad");
        }
        return new ActividadOrden(catalogoActividadId, descripcion, ordenSecuencia, true, en);
    }
}

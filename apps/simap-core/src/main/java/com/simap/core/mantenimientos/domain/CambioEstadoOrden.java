package com.simap.core.mantenimientos.domain;

import java.time.Instant;

public record CambioEstadoOrden(
        EstadoOrden estadoAnterior,
        EstadoOrden estadoNuevo,
        Long usuarioId,
        String motivo,
        Instant registradoEn) {

    public CambioEstadoOrden {
        if (estadoNuevo == null) {
            throw new IllegalArgumentException("Se requiere el estado nuevo para el historial");
        }
        if (registradoEn == null) {
            throw new IllegalArgumentException("Se requiere la fecha de registro del cambio de estado");
        }
        if (estadoNuevo == EstadoOrden.RECHAZADA && (motivo == null || motivo.isBlank())) {
            throw new IllegalArgumentException("El rechazo de una orden exige un motivo obligatorio");
        }
        motivo = motivo == null || motivo.isBlank() ? null : motivo.trim();
    }
}

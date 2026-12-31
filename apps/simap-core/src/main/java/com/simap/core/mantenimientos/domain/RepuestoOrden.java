package com.simap.core.mantenimientos.domain;

import java.math.BigDecimal;

public record RepuestoOrden(
        Long catalogoRepuestoId,
        String descripcion,
        BigDecimal cantidad,
        String unidad,
        String observaciones) {

    public RepuestoOrden {
        if (descripcion == null || descripcion.isBlank()) {
            throw new IllegalArgumentException("Se requiere la descripción del repuesto");
        }
        if (cantidad == null || cantidad.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("La cantidad del repuesto debe ser mayor que cero");
        }
        descripcion = descripcion.trim();
    }
}

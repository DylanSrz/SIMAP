package com.simap.core.mantenimientos.domain;

import java.time.LocalDate;

public record ServicioExternoOrden(
        String proveedorNombre,
        String descripcionServicio,
        LocalDate fechaServicio,
        String observaciones) {

    public ServicioExternoOrden {
        if (proveedorNombre == null || proveedorNombre.isBlank()) {
            throw new IllegalArgumentException("Se requiere el nombre del proveedor del servicio externo");
        }
        if (descripcionServicio == null || descripcionServicio.isBlank()) {
            throw new IllegalArgumentException("Se requiere la descripción del servicio externo");
        }
        proveedorNombre = proveedorNombre.trim();
        descripcionServicio = descripcionServicio.trim();
    }
}

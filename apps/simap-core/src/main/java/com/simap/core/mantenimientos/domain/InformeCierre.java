package com.simap.core.mantenimientos.domain;

import java.time.Instant;
import java.util.List;

public record InformeCierre(
        Integer tiempoRealMinutos,
        Instant fechaFinReal,
        Long causaFallaId,
        String causaFallaDetalle,
        List<RepuestoOrden> repuestos,
        boolean sinRepuestos,
        List<ServicioExternoOrden> serviciosExternos,
        boolean sinServiciosExternos,
        String observacionesCierre,
        List<String> adjuntos) {

    public InformeCierre {
        repuestos = repuestos == null ? List.of() : List.copyOf(repuestos);
        serviciosExternos = serviciosExternos == null ? List.of() : List.copyOf(serviciosExternos);
        adjuntos = adjuntos == null ? List.of() : List.copyOf(adjuntos);
    }
}

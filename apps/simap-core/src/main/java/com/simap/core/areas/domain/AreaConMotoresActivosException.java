package com.simap.core.areas.domain;

/**
 * Indica que un área tiene motores activos y conserva el recuento que impidió desactivarla.
 */
public final class AreaConMotoresActivosException extends IllegalStateException {

    private final long cantidadMotoresActivos;

    AreaConMotoresActivosException(long cantidadMotoresActivos) {
        super("No se puede desactivar el área. Cantidad de motores activos: " + cantidadMotoresActivos);
        this.cantidadMotoresActivos = cantidadMotoresActivos;
    }

    public long cantidadMotoresActivos() {
        return cantidadMotoresActivos;
    }
}

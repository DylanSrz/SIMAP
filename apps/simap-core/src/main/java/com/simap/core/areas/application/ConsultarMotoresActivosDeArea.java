package com.simap.core.areas.application;

/**
 * Cuenta los motores en estado ACTIVA o EN_MANTENIMIENTO asociados al área o a cualquiera de sus descendientes.
 * Para desactivar, el recuento y el cambio de estado deben coordinarse
 * con las operaciones que asocian motores activos o cambian su estado.
 */
public interface ConsultarMotoresActivosDeArea {

    long contarPorArea(long areaId);
}

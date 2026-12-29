package com.simap.core.lecturas.domain;

public record MaquinaMonitoreada(
        long id,
        String codigoInterno,
        EstadoMaquina estado,
        UmbralesMotor umbrales) {

    public MaquinaMonitoreada {
        if (id <= 0) {
            throw new IllegalArgumentException("El identificador de la máquina debe ser positivo");
        }
        if (codigoInterno == null || codigoInterno.isBlank()) {
            throw new IllegalArgumentException("Se requiere el código interno de la máquina");
        }
        if (codigoInterno.length() > LecturaSensor.LONGITUD_MAX_CODIGO_MOTOR) {
            throw new IllegalArgumentException(
                    "El código interno de la máquina no puede superar "
                            + LecturaSensor.LONGITUD_MAX_CODIGO_MOTOR + " caracteres");
        }
        if (estado == null) {
            throw new IllegalArgumentException("Se requiere el estado de la máquina");
        }
        umbrales = umbrales == null ? UmbralesMotor.SIN_UMBRALES : umbrales;
    }

    public boolean puedeRecibirLecturas() {
        return estado == EstadoMaquina.ACTIVA || estado == EstadoMaquina.EN_MANTENIMIENTO;
    }

    public boolean evaluarFueraDeRango(LecturaSensor lectura) {
        return umbrales.estaFueraDeRango(lectura);
    }
}

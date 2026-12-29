package com.simap.core.lecturas.domain;

public record DispositivoIot(
        long id,
        long maquinaId,
        String identificadorDispositivo,
        EstadoDispositivoIot estado) {

    public DispositivoIot {
        if (id <= 0) {
            throw new IllegalArgumentException("El identificador del dispositivo IoT debe ser positivo");
        }
        if (maquinaId <= 0) {
            throw new IllegalArgumentException("El identificador de la máquina asociada debe ser positivo");
        }
        if (identificadorDispositivo == null || identificadorDispositivo.isBlank()) {
            throw new IllegalArgumentException("Se requiere el identificador del dispositivo IoT");
        }
        if (identificadorDispositivo.length() > LecturaSensor.LONGITUD_MAX_DEVICE_ID) {
            throw new IllegalArgumentException(
                    "El identificador del dispositivo IoT no puede superar "
                            + LecturaSensor.LONGITUD_MAX_DEVICE_ID + " caracteres");
        }
        if (estado == null) {
            throw new IllegalArgumentException("Se requiere el estado del dispositivo IoT");
        }
    }

    public boolean perteneceAMaquina(long maquinaIdEsperada) {
        return this.maquinaId == maquinaIdEsperada;
    }

    public boolean puedeReportarLecturas() {
        return this.estado != EstadoDispositivoIot.INACTIVO;
    }
}

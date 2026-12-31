package com.simap.core.lecturas.domain;

public record LecturaRegistrada(
        long maquinaId,
        long dispositivoIotId,
        LecturaSensor lectura,
        boolean fueraDeRango) {

    public LecturaRegistrada {
        if (maquinaId <= 0) {
            throw new IllegalArgumentException("El identificador de la máquina debe ser positivo");
        }
        if (dispositivoIotId <= 0) {
            throw new IllegalArgumentException("El identificador del dispositivo IoT debe ser positivo");
        }
        if (lectura == null) {
            throw new IllegalArgumentException("Se requiere la lectura del sensor");
        }
    }
}

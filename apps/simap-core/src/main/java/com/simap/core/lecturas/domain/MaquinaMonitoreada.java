package com.simap.core.lecturas.domain;

public record MaquinaMonitoreada(
        long id,
        String codigoInterno,
        UmbralesMotor umbrales) {

    public MaquinaMonitoreada {
        if (id <= 0) {
            throw new IllegalArgumentException("El identificador de la máquina debe ser positivo");
        }
        if (codigoInterno == null || codigoInterno.isBlank()) {
            throw new IllegalArgumentException("Se requiere el código interno de la máquina");
        }
        umbrales = umbrales == null ? UmbralesMotor.SIN_UMBRALES : umbrales;
    }

    public boolean evaluarFueraDeRango(LecturaSensor lectura) {
        return umbrales.estaFueraDeRango(lectura);
    }
}

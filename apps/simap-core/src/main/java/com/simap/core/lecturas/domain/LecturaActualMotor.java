package com.simap.core.lecturas.domain;

public record LecturaActualMotor(
        MaquinaMonitoreada maquina,
        LecturaRegistrada ultimaLectura) {

    public LecturaActualMotor {
        if (maquina == null) {
            throw new IllegalArgumentException("Se requiere la máquina monitoreada");
        }
        if (ultimaLectura != null && ultimaLectura.maquinaId() != maquina.id()) {
            throw new IllegalArgumentException(
                    "La lectura no corresponde a la máquina " + maquina.codigoInterno());
        }
    }

    public boolean tieneLectura() {
        return ultimaLectura != null;
    }
}

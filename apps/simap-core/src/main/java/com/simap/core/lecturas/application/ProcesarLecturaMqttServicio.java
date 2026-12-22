package com.simap.core.lecturas.application;

import com.simap.core.lecturas.domain.LecturaSensor;

public class ProcesarLecturaMqttServicio implements ProcesarLecturaMqtt {

    private final AlmacenLecturas almacen;

    public ProcesarLecturaMqttServicio(AlmacenLecturas almacen) {
        if (almacen == null) {
            throw new IllegalArgumentException("Se requiere el almacén de lecturas");
        }
        this.almacen = almacen;
    }

    @Override
    public Resultado procesar(String codigoEnTopico, LecturaSensor lectura) {
        if (lectura == null) {
            throw new IllegalArgumentException("Se requiere la lectura del sensor");
        }
        if (!lectura.coincideConCodigoTopico(codigoEnTopico)) {
            return new Resultado(
                    Estado.RECHAZADA_TOPICO_INCONSISTENTE,
                    "El código del tópico (" + codigoEnTopico + ") no coincide con codigoMotor ("
                            + lectura.codigoMotor() + ")");
        }
        if (!almacen.registrarSiNoExiste(lectura)) {
            return new Resultado(
                    Estado.DUPLICADA,
                    "Lectura duplicada ignorada por idempotencia QoS 1 (" + lectura.claveIdempotencia() + ")");
        }
        return new Resultado(Estado.ACEPTADA, "Lectura registrada");
    }
}

package com.simap.core.lecturas.application;

import com.simap.core.lecturas.domain.LecturaSensor;

public interface ProcesarLecturaMqtt {

    Resultado procesar(String codigoEnTopico, LecturaSensor lectura);

    enum Estado {
        ACEPTADA,
        DUPLICADA,
        RECHAZADA_TOPICO_INCONSISTENTE
    }

    record Resultado(Estado estado, String detalle) {}
}

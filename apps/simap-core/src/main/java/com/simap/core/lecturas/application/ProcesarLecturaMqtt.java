package com.simap.core.lecturas.application;

import com.simap.core.lecturas.domain.LecturaSensor;

public interface ProcesarLecturaMqtt {

    Resultado procesar(String codigoEnTopico, LecturaSensor lectura);

    enum Estado {
        ACEPTADA,
        DUPLICADA,
        RECHAZADA_TOPICO_INCONSISTENTE,
        RECHAZADA_MAQUINA_DESCONOCIDA,
        RECHAZADA_MAQUINA_NO_OPERATIVA,
        RECHAZADA_DISPOSITIVO_INCONSISTENTE,
        RECHAZADA_DISPOSITIVO_INACTIVO
    }

    record Resultado(Estado estado, String detalle, boolean fueraDeRango) {
        public Resultado(Estado estado, String detalle) {
            this(estado, detalle, false);
        }
    }
}

package com.simap.core.lecturas.infrastructure;

import com.simap.core.lecturas.application.AlmacenLecturas;
import com.simap.core.lecturas.domain.LecturaSensor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

class AlmacenLecturasEnMemoria implements AlmacenLecturas {

    static final int CAPACIDAD_MAXIMA = 200;

    private final Map<LecturaSensor.ClaveIdempotencia, LecturaSensor> lecturas = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<LecturaSensor.ClaveIdempotencia, LecturaSensor> eldest) {
            return size() > CAPACIDAD_MAXIMA;
        }
    };

    @Override
    public synchronized boolean registrarSiNoExiste(LecturaSensor lectura) {
        var clave = lectura.claveIdempotencia();
        if (lecturas.containsKey(clave)) {
            return false;
        }
        lecturas.put(clave, lectura);
        return true;
    }

    @Override
    public synchronized List<LecturaSensor> listarRecientes() {
        var lista = new ArrayList<>(lecturas.values());
        Collections.reverse(lista);
        return List.copyOf(lista);
    }
}

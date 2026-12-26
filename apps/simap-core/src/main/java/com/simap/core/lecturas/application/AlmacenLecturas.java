package com.simap.core.lecturas.application;

import com.simap.core.lecturas.domain.LecturaSensor;

import java.util.List;

public interface AlmacenLecturas {

    boolean registrarSiNoExiste(LecturaSensor lectura);

    List<LecturaSensor> listarRecientes();
}

package com.simap.core.lecturas.application;

import com.simap.core.lecturas.domain.LecturaSensor;

import java.util.List;

@FunctionalInterface
public interface ConsultarLecturasRecientes {

    List<LecturaSensor> listar();
}

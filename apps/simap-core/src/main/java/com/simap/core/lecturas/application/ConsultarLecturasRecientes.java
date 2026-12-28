package com.simap.core.lecturas.application;

import com.simap.core.lecturas.domain.LecturaRegistrada;

import java.util.List;

@FunctionalInterface
public interface ConsultarLecturasRecientes {

    List<LecturaRegistrada> listar();
}

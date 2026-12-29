package com.simap.core.lecturas.application;

import com.simap.core.lecturas.domain.LecturaRegistrada;

import java.util.List;

public interface RepositorioLecturas {

    boolean guardarSiNoExiste(LecturaRegistrada lectura);

    List<LecturaRegistrada> listarRecientes(int limite);
}

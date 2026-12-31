package com.simap.core.lecturas.application;

import com.simap.core.lecturas.domain.LecturaRegistrada;

@FunctionalInterface
public interface PublicadorLecturasEnVivo {

    PublicadorLecturasEnVivo SIN_ACCION = lectura -> {};

    void publicar(LecturaRegistrada lectura);
}

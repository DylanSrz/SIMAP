package com.simap.core.lecturas.application;

import com.simap.core.lecturas.domain.ConsultaLecturasHistoricas;
import com.simap.core.lecturas.domain.LecturaRegistrada;
import com.simap.core.lecturas.domain.PaginaLecturas;

import java.util.Optional;

public interface RepositorioConsultasLecturas {

    PaginaLecturas buscarPorMaquinaYRango(long maquinaId, ConsultaLecturasHistoricas consulta);

    Optional<LecturaRegistrada> buscarUltimaPorMaquina(long maquinaId);
}

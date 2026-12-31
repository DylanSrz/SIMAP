package com.simap.core.lecturas.application;

import com.simap.core.lecturas.domain.ConsultaLecturasHistoricas;
import com.simap.core.lecturas.domain.LecturaActualMotor;
import com.simap.core.lecturas.domain.PaginaLecturas;

import java.util.Optional;

public interface ConsultarLecturasMotor {

    Optional<PaginaLecturas> consultarHistorico(ConsultaLecturasHistoricas consulta);

    Optional<LecturaActualMotor> consultarActual(String codigoInterno);
}

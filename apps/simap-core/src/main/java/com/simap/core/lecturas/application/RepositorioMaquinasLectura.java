package com.simap.core.lecturas.application;

import com.simap.core.lecturas.domain.MaquinaMonitoreada;
import com.simap.core.lecturas.domain.UmbralesMotor;

import java.util.Optional;

public interface RepositorioMaquinasLectura {

    Optional<MaquinaMonitoreada> buscarPorCodigoInterno(String codigoInterno);

    Optional<MaquinaMonitoreada> actualizarUmbrales(String codigoInterno, UmbralesMotor umbrales);
}

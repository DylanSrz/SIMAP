package com.simap.core.lecturas.application;

import com.simap.core.lecturas.domain.MaquinaMonitoreada;
import com.simap.core.lecturas.domain.UmbralesMotor;

import java.util.Optional;

public interface ConfigurarUmbralesMotor {

    Optional<MaquinaMonitoreada> consultar(String codigoInterno);

    Optional<MaquinaMonitoreada> configurar(String codigoInterno, UmbralesMotor umbrales);
}

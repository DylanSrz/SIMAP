package com.simap.core.referencia.application;

import java.util.Optional;

public interface ConsultarRequisitoManual {

    Optional<Resultado> consultar(String codigo);

    record Resultado(String codigo, boolean cumple) {}
}

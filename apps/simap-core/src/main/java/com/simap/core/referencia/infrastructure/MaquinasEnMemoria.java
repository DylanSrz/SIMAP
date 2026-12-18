package com.simap.core.referencia.infrastructure;

import com.simap.core.referencia.application.RepositorioMaquinas;
import com.simap.core.referencia.domain.Maquina;

import java.util.Map;
import java.util.Optional;

class MaquinasEnMemoria implements RepositorioMaquinas {

    private final Map<String, Maquina> maquinas = Map.of(
            "MOT-01", new Maquina("MOT-01", 1),
            "MOT-02", new Maquina("MOT-02", 0));

    @Override
    public Optional<Maquina> buscarPorCodigo(String codigo) {
        return Optional.ofNullable(maquinas.get(codigo));
    }
}

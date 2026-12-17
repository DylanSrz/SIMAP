package com.simap.core.referencia.application;

import com.simap.core.referencia.domain.Maquina;

import java.util.Optional;

public interface RepositorioMaquinas {

    Optional<Maquina> buscarPorCodigo(String codigo);
}

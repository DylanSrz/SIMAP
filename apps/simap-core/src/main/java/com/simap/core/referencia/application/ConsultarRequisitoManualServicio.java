package com.simap.core.referencia.application;

import java.util.Optional;

public class ConsultarRequisitoManualServicio implements ConsultarRequisitoManual {

    private final RepositorioMaquinas maquinas;

    public ConsultarRequisitoManualServicio(RepositorioMaquinas maquinas) {
        this.maquinas = maquinas;
    }

    @Override
    public Optional<Resultado> consultar(String codigo) {
        return maquinas.buscarPorCodigo(codigo)
                .map(maquina -> new Resultado(maquina.codigo(), maquina.cumpleRequisitoDeManual()));
    }
}

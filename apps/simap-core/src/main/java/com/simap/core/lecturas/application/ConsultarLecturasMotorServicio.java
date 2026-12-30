package com.simap.core.lecturas.application;

import com.simap.core.lecturas.domain.ConsultaLecturasHistoricas;
import com.simap.core.lecturas.domain.LecturaActualMotor;
import com.simap.core.lecturas.domain.LecturaRegistrada;
import com.simap.core.lecturas.domain.MaquinaMonitoreada;
import com.simap.core.lecturas.domain.PaginaLecturas;

import java.util.Optional;

public class ConsultarLecturasMotorServicio implements ConsultarLecturasMotor {

    private final RepositorioMaquinasLectura repositorioMaquinas;
    private final RepositorioConsultasLecturas repositorioConsultas;

    public ConsultarLecturasMotorServicio(
            RepositorioMaquinasLectura repositorioMaquinas,
            RepositorioConsultasLecturas repositorioConsultas) {
        if (repositorioMaquinas == null) {
            throw new IllegalArgumentException("Se requiere el repositorio de máquinas");
        }
        if (repositorioConsultas == null) {
            throw new IllegalArgumentException("Se requiere el repositorio de consultas de lecturas");
        }
        this.repositorioMaquinas = repositorioMaquinas;
        this.repositorioConsultas = repositorioConsultas;
    }

    @Override
    public Optional<PaginaLecturas> consultarHistorico(ConsultaLecturasHistoricas consulta) {
        if (consulta == null) {
            throw new IllegalArgumentException("Se requieren los parámetros de consulta de lecturas");
        }
        Optional<MaquinaMonitoreada> maquina = repositorioMaquinas.buscarPorCodigoInterno(consulta.codigoInterno());
        if (maquina.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(repositorioConsultas.buscarPorMaquinaYRango(maquina.get().id(), consulta));
    }

    @Override
    public Optional<LecturaActualMotor> consultarActual(String codigoInterno) {
        String codigo = ConsultaLecturasHistoricas.normalizarCodigoInterno(codigoInterno);
        Optional<MaquinaMonitoreada> maquina = repositorioMaquinas.buscarPorCodigoInterno(codigo);
        if (maquina.isEmpty()) {
            return Optional.empty();
        }
        LecturaRegistrada ultima = repositorioConsultas.buscarUltimaPorMaquina(maquina.get().id()).orElse(null);
        return Optional.of(new LecturaActualMotor(maquina.get(), ultima));
    }
}

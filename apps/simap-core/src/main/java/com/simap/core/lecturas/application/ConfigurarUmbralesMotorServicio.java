package com.simap.core.lecturas.application;

import com.simap.core.lecturas.domain.MaquinaMonitoreada;
import com.simap.core.lecturas.domain.UmbralesMotor;

import java.util.Optional;

public class ConfigurarUmbralesMotorServicio implements ConfigurarUmbralesMotor {

    private final RepositorioMaquinasLectura repositorioMaquinas;

    public ConfigurarUmbralesMotorServicio(RepositorioMaquinasLectura repositorioMaquinas) {
        if (repositorioMaquinas == null) {
            throw new IllegalArgumentException("Se requiere el repositorio de máquinas");
        }
        this.repositorioMaquinas = repositorioMaquinas;
    }

    @Override
    public Optional<MaquinaMonitoreada> consultar(String codigoInterno) {
        validarCodigo(codigoInterno);
        return repositorioMaquinas.buscarPorCodigoInterno(codigoInterno.trim());
    }

    @Override
    public Optional<MaquinaMonitoreada> configurar(String codigoInterno, UmbralesMotor umbrales) {
        validarCodigo(codigoInterno);
        if (umbrales == null) {
            throw new IllegalArgumentException("Se requieren los umbrales del motor");
        }
        return repositorioMaquinas.actualizarUmbrales(codigoInterno.trim(), umbrales);
    }

    private static void validarCodigo(String codigoInterno) {
        if (codigoInterno == null || codigoInterno.isBlank()) {
            throw new IllegalArgumentException("Se requiere el código interno de la máquina");
        }
    }
}

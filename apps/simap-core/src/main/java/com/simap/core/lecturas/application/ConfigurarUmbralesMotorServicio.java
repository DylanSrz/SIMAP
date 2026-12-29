package com.simap.core.lecturas.application;

import com.simap.core.lecturas.domain.LecturaSensor;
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
        return repositorioMaquinas.buscarPorCodigoInterno(validarYNormalizarCodigo(codigoInterno));
    }

    @Override
    public Optional<MaquinaMonitoreada> configurar(String codigoInterno, CambioUmbrales cambio) {
        String codigo = validarYNormalizarCodigo(codigoInterno);
        if (cambio == null) {
            throw new IllegalArgumentException("Se requieren los cambios de umbrales del motor");
        }
        Optional<MaquinaMonitoreada> existente = repositorioMaquinas.buscarPorCodigoInterno(codigo);
        if (existente.isEmpty()) {
            return Optional.empty();
        }
        UmbralesMotor actualizados = cambio.aplicarSobre(existente.get().umbrales());
        return repositorioMaquinas.actualizarUmbrales(codigo, actualizados);
    }

    private static String validarYNormalizarCodigo(String codigoInterno) {
        if (codigoInterno == null || codigoInterno.isBlank()) {
            throw new IllegalArgumentException("Se requiere el código interno de la máquina");
        }
        String normalizado = codigoInterno.trim();
        if (normalizado.length() > LecturaSensor.LONGITUD_MAX_CODIGO_MOTOR) {
            throw new IllegalArgumentException(
                    "El código interno de la máquina no puede superar "
                            + LecturaSensor.LONGITUD_MAX_CODIGO_MOTOR + " caracteres");
        }
        return normalizado;
    }
}

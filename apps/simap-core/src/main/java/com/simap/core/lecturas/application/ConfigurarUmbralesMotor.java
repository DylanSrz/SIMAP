package com.simap.core.lecturas.application;

import com.simap.core.lecturas.domain.MaquinaMonitoreada;
import com.simap.core.lecturas.domain.UmbralesMotor;

import java.math.BigDecimal;
import java.util.Optional;

public interface ConfigurarUmbralesMotor {

    Optional<MaquinaMonitoreada> consultar(String codigoInterno);

    Optional<MaquinaMonitoreada> configurar(String codigoInterno, CambioUmbrales cambio);

    record CambioUmbrales(
            boolean actualizarTemperaturaAlerta,
            BigDecimal temperaturaAlertaC,
            boolean actualizarTemperaturaCritica,
            BigDecimal temperaturaCriticaC,
            boolean actualizarHumedadMaxima,
            BigDecimal humedadMaximaPct) {

        public CambioUmbrales {
            if (!actualizarTemperaturaAlerta && !actualizarTemperaturaCritica && !actualizarHumedadMaxima) {
                throw new IllegalArgumentException(
                        "Debe indicar al menos un umbral para actualizar "
                                + "(temperaturaAlertaC, temperaturaCriticaC o humedadMaximaPct)");
            }
            var validados = new UmbralesMotor(
                    actualizarTemperaturaAlerta ? temperaturaAlertaC : null,
                    actualizarTemperaturaCritica ? temperaturaCriticaC : null,
                    actualizarHumedadMaxima ? humedadMaximaPct : null);
            temperaturaAlertaC = validados.temperaturaAlertaC();
            temperaturaCriticaC = validados.temperaturaCriticaC();
            humedadMaximaPct = validados.humedadMaximaPct();
        }

        public UmbralesMotor aplicarSobre(UmbralesMotor actuales) {
            UmbralesMotor base = actuales == null ? UmbralesMotor.SIN_UMBRALES : actuales;
            return new UmbralesMotor(
                    actualizarTemperaturaAlerta ? temperaturaAlertaC : base.temperaturaAlertaC(),
                    actualizarTemperaturaCritica ? temperaturaCriticaC : base.temperaturaCriticaC(),
                    actualizarHumedadMaxima ? humedadMaximaPct : base.humedadMaximaPct());
        }
    }
}

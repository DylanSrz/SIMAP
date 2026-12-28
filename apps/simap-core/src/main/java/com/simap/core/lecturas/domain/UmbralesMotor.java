package com.simap.core.lecturas.domain;

import java.math.BigDecimal;

public record UmbralesMotor(
        BigDecimal temperaturaAlertaC,
        BigDecimal temperaturaCriticaC,
        BigDecimal humedadMaximaPct) {

    public static final UmbralesMotor SIN_UMBRALES = new UmbralesMotor(null, null, null);

    public UmbralesMotor {
        validarTemperatura(temperaturaAlertaC, "alerta");
        validarTemperatura(temperaturaCriticaC, "crítica");
        if (temperaturaAlertaC != null
                && temperaturaCriticaC != null
                && temperaturaCriticaC.compareTo(temperaturaAlertaC) <= 0) {
            throw new IllegalArgumentException(
                    "El umbral de temperatura crítica debe ser mayor que el umbral de alerta");
        }
        if (humedadMaximaPct != null
                && (humedadMaximaPct.compareTo(LecturaSensor.HUMEDAD_MIN_PCT) < 0
                || humedadMaximaPct.compareTo(LecturaSensor.HUMEDAD_MAX_PCT) > 0)) {
            throw new IllegalArgumentException(
                    "El umbral de humedad máxima debe estar entre "
                            + LecturaSensor.HUMEDAD_MIN_PCT + "% y " + LecturaSensor.HUMEDAD_MAX_PCT + "%");
        }
    }

    public boolean superaTemperaturaAlerta(BigDecimal temperaturaC) {
        return temperaturaC != null
                && temperaturaAlertaC != null
                && temperaturaC.compareTo(temperaturaAlertaC) > 0;
    }

    public boolean superaTemperaturaCritica(BigDecimal temperaturaC) {
        return temperaturaC != null
                && temperaturaCriticaC != null
                && temperaturaC.compareTo(temperaturaCriticaC) > 0;
    }

    public boolean superaHumedadMaxima(BigDecimal humedadRelativaPct) {
        return humedadRelativaPct != null
                && humedadMaximaPct != null
                && humedadRelativaPct.compareTo(humedadMaximaPct) > 0;
    }

    public boolean estaFueraDeRango(LecturaSensor lectura) {
        if (lectura == null) {
            throw new IllegalArgumentException("Se requiere la lectura del sensor para evaluar umbrales");
        }
        return superaTemperaturaAlerta(lectura.temperaturaC())
                || superaTemperaturaCritica(lectura.temperaturaC())
                || superaHumedadMaxima(lectura.humedadRelativaPct());
    }

    private static void validarTemperatura(BigDecimal temperaturaC, String etiqueta) {
        if (temperaturaC != null
                && (temperaturaC.compareTo(LecturaSensor.TEMPERATURA_MIN_C) < 0
                || temperaturaC.compareTo(LecturaSensor.TEMPERATURA_MAX_C) > 0)) {
            throw new IllegalArgumentException(
                    "El umbral de temperatura " + etiqueta + " debe estar entre "
                            + LecturaSensor.TEMPERATURA_MIN_C + " °C y " + LecturaSensor.TEMPERATURA_MAX_C + " °C");
        }
    }
}

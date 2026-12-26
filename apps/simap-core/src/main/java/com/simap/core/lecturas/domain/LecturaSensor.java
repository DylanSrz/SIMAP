package com.simap.core.lecturas.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record LecturaSensor(
        String deviceId,
        String codigoMotor,
        BigDecimal temperaturaC,
        BigDecimal humedadRelativaPct,
        Instant registradoEn,
        Instant recibidoEn,
        OrigenLectura origen,
        Map<String, Object> extra) {

    public static final BigDecimal TEMPERATURA_MIN_C = new BigDecimal("-40");
    public static final BigDecimal TEMPERATURA_MAX_C = new BigDecimal("250");
    public static final BigDecimal HUMEDAD_MIN_PCT = BigDecimal.ZERO;
    public static final BigDecimal HUMEDAD_MAX_PCT = new BigDecimal("100");

    public LecturaSensor {
        if (deviceId == null || deviceId.isBlank()) {
            throw new IllegalArgumentException("Se requiere el identificador del dispositivo (deviceId)");
        }
        if (codigoMotor == null || codigoMotor.isBlank()) {
            throw new IllegalArgumentException("Se requiere el código del motor (codigoMotor)");
        }
        if (temperaturaC == null && humedadRelativaPct == null) {
            throw new IllegalArgumentException("La lectura debe incluir al menos temperatura o humedad");
        }
        if (temperaturaC != null
                && (temperaturaC.compareTo(TEMPERATURA_MIN_C) < 0
                || temperaturaC.compareTo(TEMPERATURA_MAX_C) > 0)) {
            throw new IllegalArgumentException(
                    "La temperatura debe estar entre " + TEMPERATURA_MIN_C + " °C y " + TEMPERATURA_MAX_C + " °C");
        }
        if (humedadRelativaPct != null
                && (humedadRelativaPct.compareTo(HUMEDAD_MIN_PCT) < 0
                || humedadRelativaPct.compareTo(HUMEDAD_MAX_PCT) > 0)) {
            throw new IllegalArgumentException(
                    "La humedad relativa debe estar entre " + HUMEDAD_MIN_PCT + "% y " + HUMEDAD_MAX_PCT + "%");
        }
        if (registradoEn == null) {
            throw new IllegalArgumentException("Se requiere la marca de tiempo de la lectura (registradoEn)");
        }
        if (recibidoEn == null) {
            throw new IllegalArgumentException("Se requiere la marca de tiempo de recepción (recibidoEn)");
        }
        if (origen == null) {
            throw new IllegalArgumentException("Se requiere el origen de la lectura (ESP32 o SIMULADOR)");
        }
        extra = extra == null || extra.isEmpty()
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(extra));
    }

    public boolean coincideConCodigoTopico(String codigoEnTopico) {
        return codigoEnTopico != null && codigoMotor.equals(codigoEnTopico);
    }

    public ClaveIdempotencia claveIdempotencia() {
        return new ClaveIdempotencia(deviceId, registradoEn);
    }

    public record ClaveIdempotencia(String deviceId, Instant registradoEn) {}
}

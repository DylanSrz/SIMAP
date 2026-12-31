package com.simap.core.lecturas.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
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

    public static final int LONGITUD_MAX_DEVICE_ID = 100;
    public static final int LONGITUD_MAX_CODIGO_MOTOR = 50;
    public static final int ESCALA_DECIMALES = 2;

    public static final BigDecimal TEMPERATURA_MIN_C = new BigDecimal("-40");
    public static final BigDecimal TEMPERATURA_MAX_C = new BigDecimal("250");
    public static final BigDecimal HUMEDAD_MIN_PCT = BigDecimal.ZERO;
    public static final BigDecimal HUMEDAD_MAX_PCT = new BigDecimal("100");

    public LecturaSensor {
        if (deviceId == null || deviceId.isBlank()) {
            throw new IllegalArgumentException("Se requiere el identificador del dispositivo (deviceId)");
        }
        if (deviceId.length() > LONGITUD_MAX_DEVICE_ID) {
            throw new IllegalArgumentException(
                    "El identificador del dispositivo (deviceId) no puede superar "
                            + LONGITUD_MAX_DEVICE_ID + " caracteres");
        }
        if (contieneCaracteresDeControl(deviceId)) {
            throw new IllegalArgumentException(
                    "El identificador del dispositivo (deviceId) no puede contener saltos de línea ni caracteres de control");
        }
        if (codigoMotor == null || codigoMotor.isBlank()) {
            throw new IllegalArgumentException("Se requiere el código del motor (codigoMotor)");
        }
        if (codigoMotor.length() > LONGITUD_MAX_CODIGO_MOTOR) {
            throw new IllegalArgumentException(
                    "El código del motor (codigoMotor) no puede superar "
                            + LONGITUD_MAX_CODIGO_MOTOR + " caracteres");
        }
        if (contieneCaracteresDeControl(codigoMotor)) {
            throw new IllegalArgumentException(
                    "El código del motor (codigoMotor) no puede contener saltos de línea ni caracteres de control");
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
        // Normaliza a 2 decimales (HALF_UP) para coincidir con NUMERIC(6,2)/NUMERIC(5,2) en PostgreSQL
        // antes de evaluar los umbrales y evitar discrepancias entre el valor guardado y fuera_de_rango.
        temperaturaC = normalizarEscala(temperaturaC);
        humedadRelativaPct = normalizarEscala(humedadRelativaPct);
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

    private static BigDecimal normalizarEscala(BigDecimal valor) {
        return valor == null ? null : valor.setScale(ESCALA_DECIMALES, RoundingMode.HALF_UP);
    }

    private static boolean contieneCaracteresDeControl(String valor) {
        for (int i = 0; i < valor.length(); i++) {
            if (Character.isISOControl(valor.charAt(i))) {
                return true;
            }
        }
        return false;
    }
}

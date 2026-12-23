package com.simap.core.lecturas.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LecturaSensorTest {

    private static final Instant REGISTRADO = Instant.parse("2026-12-22T15:30:00Z");
    private static final Instant RECIBIDO = Instant.parse("2026-12-22T15:30:01Z");

    @Test
    void creaLecturaValidaConTemperaturaYHumedad() {
        var lectura = new LecturaSensor(
                "esp32-mot-001",
                "MOT-001",
                new BigDecimal("68.4"),
                new BigDecimal("54.2"),
                REGISTRADO,
                RECIBIDO,
                OrigenLectura.ESP32,
                null);

        assertEquals("esp32-mot-001", lectura.deviceId());
        assertEquals("MOT-001", lectura.codigoMotor());
        assertEquals(new BigDecimal("68.4"), lectura.temperaturaC());
        assertEquals(new BigDecimal("54.2"), lectura.humedadRelativaPct());
        assertEquals(Map.of(), lectura.extra());
        assertTrue(lectura.coincideConCodigoTopico("MOT-001"));
        assertFalse(lectura.coincideConCodigoTopico("MOT-002"));
        assertEquals(new LecturaSensor.ClaveIdempotencia("esp32-mot-001", REGISTRADO), lectura.claveIdempotencia());
    }

    @Test
    void aceptaLecturaConSoloTemperaturaOSoloHumedad() {
        var soloTemperatura = new LecturaSensor(
                "esp32-mot-001", "MOT-001", new BigDecimal("25.0"), null,
                REGISTRADO, RECIBIDO, OrigenLectura.ESP32, Map.of());
        var soloHumedad = new LecturaSensor(
                "esp32-mot-001", "MOT-001", null, new BigDecimal("60.0"),
                REGISTRADO, RECIBIDO, OrigenLectura.SIMULADOR, Map.of());

        assertEquals(new BigDecimal("25.0"), soloTemperatura.temperaturaC());
        assertEquals(new BigDecimal("60.0"), soloHumedad.humedadRelativaPct());
    }

    @Test
    void rechazaLecturaSinTemperaturaNiHumedad() {
        assertThrows(IllegalArgumentException.class, () -> new LecturaSensor(
                "esp32-mot-001", "MOT-001", null, null,
                REGISTRADO, RECIBIDO, OrigenLectura.ESP32, Map.of()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"-40.01", "250.01"})
    void rechazaTemperaturaFueraDeRangoFisico(String temperatura) {
        assertThrows(IllegalArgumentException.class, () -> new LecturaSensor(
                "esp32-mot-001", "MOT-001", new BigDecimal(temperatura), new BigDecimal("50"),
                REGISTRADO, RECIBIDO, OrigenLectura.ESP32, Map.of()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"-40", "0", "250"})
    void aceptaTemperaturaEnLosLimitesFisicos(String temperatura) {
        var lectura = new LecturaSensor(
                "esp32-mot-001", "MOT-001", new BigDecimal(temperatura), null,
                REGISTRADO, RECIBIDO, OrigenLectura.ESP32, Map.of());
        assertEquals(new BigDecimal(temperatura), lectura.temperaturaC());
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.01", "100.01"})
    void rechazaHumedadFueraDeRango(String humedad) {
        assertThrows(IllegalArgumentException.class, () -> new LecturaSensor(
                "esp32-mot-001", "MOT-001", new BigDecimal("30"), new BigDecimal(humedad),
                REGISTRADO, RECIBIDO, OrigenLectura.ESP32, Map.of()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "100"})
    void aceptaHumedadEnLosLimites(String humedad) {
        var lectura = new LecturaSensor(
                "esp32-mot-001", "MOT-001", null, new BigDecimal(humedad),
                REGISTRADO, RECIBIDO, OrigenLectura.ESP32, Map.of());
        assertEquals(new BigDecimal(humedad), lectura.humedadRelativaPct());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void requiereDeviceId(String deviceId) {
        assertThrows(IllegalArgumentException.class, () -> new LecturaSensor(
                deviceId, "MOT-001", new BigDecimal("25"), new BigDecimal("50"),
                REGISTRADO, RECIBIDO, OrigenLectura.ESP32, Map.of()));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void requiereCodigoMotor(String codigoMotor) {
        assertThrows(IllegalArgumentException.class, () -> new LecturaSensor(
                "esp32-mot-001", codigoMotor, new BigDecimal("25"), new BigDecimal("50"),
                REGISTRADO, RECIBIDO, OrigenLectura.ESP32, Map.of()));
    }

    @Test
    void requiereMarcasDeTiempoYOrigen() {
        assertThrows(IllegalArgumentException.class, () -> new LecturaSensor(
                "esp32-mot-001", "MOT-001", new BigDecimal("25"), null,
                null, RECIBIDO, OrigenLectura.ESP32, Map.of()));
        assertThrows(IllegalArgumentException.class, () -> new LecturaSensor(
                "esp32-mot-001", "MOT-001", new BigDecimal("25"), null,
                REGISTRADO, null, OrigenLectura.ESP32, Map.of()));
        assertThrows(IllegalArgumentException.class, () -> new LecturaSensor(
                "esp32-mot-001", "MOT-001", new BigDecimal("25"), null,
                REGISTRADO, RECIBIDO, null, Map.of()));
    }

    @Test
    void protegeElMapaExtraContraModificacionesExternas() {
        Map<String, Object> entrada = new HashMap<>();
        entrada.put("rssi", -62);
        var lectura = new LecturaSensor(
                "esp32-mot-001", "MOT-001", new BigDecimal("25"), new BigDecimal("50"),
                REGISTRADO, RECIBIDO, OrigenLectura.ESP32, entrada);

        entrada.put("rssi", -99);

        assertEquals(-62, lectura.extra().get("rssi"));
        assertThrows(UnsupportedOperationException.class, () -> lectura.extra().put("nuevo", 1));
    }
}

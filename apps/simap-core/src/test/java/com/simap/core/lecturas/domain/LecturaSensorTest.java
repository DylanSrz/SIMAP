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
    void creaLecturaValidaConTemperaturaYHumedadNormalizadasADosDecimales() {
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
        assertEquals(new BigDecimal("68.40"), lectura.temperaturaC());
        assertEquals(new BigDecimal("54.20"), lectura.humedadRelativaPct());
        assertEquals(Map.of(), lectura.extra());
        assertTrue(lectura.coincideConCodigoTopico("MOT-001"));
        assertFalse(lectura.coincideConCodigoTopico("MOT-002"));
        assertEquals(new LecturaSensor.ClaveIdempotencia("esp32-mot-001", REGISTRADO), lectura.claveIdempotencia());
    }

    @Test
    void normalizaLecturaConMasDeDosDecimalesUsandoHalfUpComoPostgres() {
        var redondeaAbajo = new LecturaSensor(
                "esp32-mot-001", "MOT-001", new BigDecimal("70.001"), new BigDecimal("75.004"),
                REGISTRADO, RECIBIDO, OrigenLectura.ESP32, Map.of());
        var redondeaArriba = new LecturaSensor(
                "esp32-mot-001", "MOT-001", new BigDecimal("70.005"), new BigDecimal("75.005"),
                REGISTRADO, RECIBIDO, OrigenLectura.ESP32, Map.of());

        assertEquals(new BigDecimal("70.00"), redondeaAbajo.temperaturaC());
        assertEquals(new BigDecimal("75.00"), redondeaAbajo.humedadRelativaPct());
        assertEquals(new BigDecimal("70.01"), redondeaArriba.temperaturaC());
        assertEquals(new BigDecimal("75.01"), redondeaArriba.humedadRelativaPct());
    }

    @Test
    void aceptaLecturaConSoloTemperaturaOSoloHumedad() {
        var soloTemperatura = new LecturaSensor(
                "esp32-mot-001", "MOT-001", new BigDecimal("25.0"), null,
                REGISTRADO, RECIBIDO, OrigenLectura.ESP32, Map.of());
        var soloHumedad = new LecturaSensor(
                "esp32-mot-001", "MOT-001", null, new BigDecimal("60.0"),
                REGISTRADO, RECIBIDO, OrigenLectura.SIMULADOR, Map.of());

        assertEquals(new BigDecimal("25.00"), soloTemperatura.temperaturaC());
        assertEquals(new BigDecimal("60.00"), soloHumedad.humedadRelativaPct());
    }

    @Test
    void rechazaLecturaSinTemperaturaNiHumedad() {
        assertThrows(IllegalArgumentException.class, () -> new LecturaSensor(
                "esp32-mot-001", "MOT-001", null, null,
                REGISTRADO, RECIBIDO, OrigenLectura.ESP32, Map.of()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"-40.01", "-40.001", "250.01", "250.001"})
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
        assertEquals(0, new BigDecimal(temperatura).compareTo(lectura.temperaturaC()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.01", "100.01", "100.001"})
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
        assertEquals(0, new BigDecimal(humedad).compareTo(lectura.humedadRelativaPct()));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void requiereDeviceId(String deviceId) {
        assertThrows(IllegalArgumentException.class, () -> new LecturaSensor(
                deviceId, "MOT-001", new BigDecimal("25"), new BigDecimal("50"),
                REGISTRADO, RECIBIDO, OrigenLectura.ESP32, Map.of()));
    }

    @Test
    void rechazaDeviceIdOCodigoMotorQueSuperanLongitudMaximaDeEsquema() {
        String deviceIdLargo = "d".repeat(LecturaSensor.LONGITUD_MAX_DEVICE_ID + 1);
        String codigoLargo = "M".repeat(LecturaSensor.LONGITUD_MAX_CODIGO_MOTOR + 1);

        assertThrows(IllegalArgumentException.class, () -> new LecturaSensor(
                deviceIdLargo, "MOT-001", new BigDecimal("25"), new BigDecimal("50"),
                REGISTRADO, RECIBIDO, OrigenLectura.ESP32, Map.of()));
        assertThrows(IllegalArgumentException.class, () -> new LecturaSensor(
                "esp32-01", codigoLargo, new BigDecimal("25"), new BigDecimal("50"),
                REGISTRADO, RECIBIDO, OrigenLectura.ESP32, Map.of()));

        var enLimite = new LecturaSensor(
                "d".repeat(LecturaSensor.LONGITUD_MAX_DEVICE_ID),
                "M".repeat(LecturaSensor.LONGITUD_MAX_CODIGO_MOTOR),
                new BigDecimal("25"),
                null,
                REGISTRADO,
                RECIBIDO,
                OrigenLectura.ESP32,
                Map.of());
        assertEquals(LecturaSensor.LONGITUD_MAX_DEVICE_ID, enLimite.deviceId().length());
        assertEquals(LecturaSensor.LONGITUD_MAX_CODIGO_MOTOR, enLimite.codigoMotor().length());
    }

    @ParameterizedTest
    @ValueSource(strings = {"esp32\n01", "esp32\r01", "esp32\t01", "esp32\0"})
    void rechazaDeviceIdOCodigoMotorConCaracteresDeControl(String invalido) {
        assertThrows(IllegalArgumentException.class, () -> new LecturaSensor(
                invalido, "MOT-001", new BigDecimal("25"), new BigDecimal("50"),
                REGISTRADO, RECIBIDO, OrigenLectura.ESP32, Map.of()));
        assertThrows(IllegalArgumentException.class, () -> new LecturaSensor(
                "esp32-mot-001", invalido, new BigDecimal("25"), new BigDecimal("50"),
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

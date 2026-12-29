package com.simap.core.lecturas.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UmbralesMotorTest {

    private static final Instant T = Instant.parse("2026-12-27T15:00:00Z");

    @Test
    void marcaDentroDeRangoCuandoNoHayUmbralesConfigurados() {
        var lectura = lectura("90.0", "95.0");

        assertFalse(UmbralesMotor.SIN_UMBRALES.estaFueraDeRango(lectura));
    }

    @Test
    void marcaFueraDeRangoSoloCuandoSuperaEstrictamenteElUmbralDeTemperatura() {
        var umbrales = new UmbralesMotor(new BigDecimal("70.00"), new BigDecimal("85.00"), new BigDecimal("80.00"));

        assertFalse(umbrales.estaFueraDeRango(lectura("70.00", "80.00")));
        assertFalse(umbrales.estaFueraDeRango(lectura("70.001", "80.004")));
        assertTrue(umbrales.estaFueraDeRango(lectura("70.005", "50.00")));
        assertTrue(umbrales.estaFueraDeRango(lectura("70.01", "50.00")));
        assertTrue(umbrales.superaTemperaturaAlerta(new BigDecimal("70.01")));
        assertFalse(umbrales.superaTemperaturaCritica(new BigDecimal("85.00")));
        assertTrue(umbrales.superaTemperaturaCritica(new BigDecimal("85.01")));
    }

    @Test
    void evaluaTemperaturaCriticaAunqueNoExistaUmbralDeAlerta() {
        var umbrales = new UmbralesMotor(null, new BigDecimal("85.00"), null);

        assertFalse(umbrales.estaFueraDeRango(lectura("85.00", "90.00")));
        assertTrue(umbrales.estaFueraDeRango(lectura("85.01", "50.00")));
    }

    @Test
    void marcaFueraDeRangoCuandoSuperaHumedadMaxima() {
        var umbrales = new UmbralesMotor(new BigDecimal("70.00"), new BigDecimal("85.00"), new BigDecimal("75.00"));

        assertFalse(umbrales.estaFueraDeRango(lectura("50.00", "75.00")));
        assertTrue(umbrales.estaFueraDeRango(lectura("50.00", "75.01")));
        assertTrue(umbrales.superaHumedadMaxima(new BigDecimal("75.01")));
    }

    @Test
    void ignoraVariableAusenteAlEvaluarUmbrales() {
        var umbrales = new UmbralesMotor(new BigDecimal("70.00"), new BigDecimal("85.00"), new BigDecimal("75.00"));

        var soloTemperaturaNormal = new LecturaSensor(
                "esp32-mot-001", "MOT-001", new BigDecimal("60.00"), null, T, T, OrigenLectura.ESP32, Map.of());
        var soloHumedadAlta = new LecturaSensor(
                "esp32-mot-001", "MOT-001", null, new BigDecimal("82.00"), T, T, OrigenLectura.ESP32, Map.of());

        assertFalse(umbrales.estaFueraDeRango(soloTemperaturaNormal));
        assertTrue(umbrales.estaFueraDeRango(soloHumedadAlta));
    }

    @Test
    void rechazaUmbralCriticoMenorOIgualAlDeAlerta() {
        assertThrows(IllegalArgumentException.class, () ->
                new UmbralesMotor(new BigDecimal("70.00"), new BigDecimal("70.00"), null));
        assertThrows(IllegalArgumentException.class, () ->
                new UmbralesMotor(new BigDecimal("75.00"), new BigDecimal("70.00"), null));
    }

    @Test
    void rechazaUmbralesConMasDeDosDecimalesSignificativosYAceptaCerosALaDerecha() {
        assertThrows(IllegalArgumentException.class, () ->
                new UmbralesMotor(new BigDecimal("70.001"), new BigDecimal("70.004"), null));
        assertThrows(IllegalArgumentException.class, () ->
                new UmbralesMotor(new BigDecimal("70.00"), new BigDecimal("85.005"), null));
        assertThrows(IllegalArgumentException.class, () ->
                new UmbralesMotor(null, null, new BigDecimal("75.123")));

        var conCeros = new UmbralesMotor(new BigDecimal("70.000"), new BigDecimal("85"), new BigDecimal("75.500"));
        assertEquals(new BigDecimal("70.00"), conCeros.temperaturaAlertaC());
        assertEquals(new BigDecimal("85.00"), conCeros.temperaturaCriticaC());
        assertEquals(new BigDecimal("75.50"), conCeros.humedadMaximaPct());
    }

    @ParameterizedTest
    @ValueSource(strings = {"-40.01", "250.01"})
    void rechazaUmbralesDeTemperaturaFueraDeRangoFisico(String valor) {
        var invalido = new BigDecimal(valor);
        assertThrows(IllegalArgumentException.class, () -> new UmbralesMotor(invalido, null, null));
        assertThrows(IllegalArgumentException.class, () -> new UmbralesMotor(null, invalido, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.01", "100.01"})
    void rechazaUmbralDeHumedadFueraDePorcentajeValido(String valor) {
        assertThrows(IllegalArgumentException.class, () ->
                new UmbralesMotor(null, null, new BigDecimal(valor)));
    }

    @Test
    void rechazaLecturaNulaAlEvaluar() {
        assertThrows(IllegalArgumentException.class, () -> UmbralesMotor.SIN_UMBRALES.estaFueraDeRango(null));
    }

    private static LecturaSensor lectura(String tempC, String humPct) {
        return new LecturaSensor(
                "esp32-mot-001",
                "MOT-001",
                new BigDecimal(tempC),
                new BigDecimal(humPct),
                T,
                T,
                OrigenLectura.ESP32,
                Map.of());
    }
}

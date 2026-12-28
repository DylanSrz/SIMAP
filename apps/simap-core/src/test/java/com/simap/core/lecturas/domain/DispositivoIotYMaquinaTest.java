package com.simap.core.lecturas.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DispositivoIotYMaquinaTest {

    private static final Instant T = Instant.parse("2026-12-27T15:00:00Z");

    @Test
    void validaPertenenciaYEstadoDelDispositivoIot() {
        var activo = new DispositivoIot(1L, 10L, "esp32-mot-001", EstadoDispositivoIot.ACTIVO);
        var desconectado = new DispositivoIot(2L, 10L, "esp32-mot-002", EstadoDispositivoIot.DESCONECTADO);
        var inactivo = new DispositivoIot(3L, 10L, "esp32-mot-003", EstadoDispositivoIot.INACTIVO);

        assertTrue(activo.perteneceAMaquina(10L));
        assertFalse(activo.perteneceAMaquina(20L));
        assertTrue(activo.puedeReportarLecturas());
        assertTrue(desconectado.puedeReportarLecturas());
        assertFalse(inactivo.puedeReportarLecturas());
    }

    @Test
    void rechazaDispositivoIotConDatosInvalidos() {
        assertThrows(IllegalArgumentException.class, () ->
                new DispositivoIot(0L, 10L, "esp32-01", EstadoDispositivoIot.ACTIVO));
        assertThrows(IllegalArgumentException.class, () ->
                new DispositivoIot(1L, 0L, "esp32-01", EstadoDispositivoIot.ACTIVO));
        assertThrows(IllegalArgumentException.class, () ->
                new DispositivoIot(1L, 10L, "   ", EstadoDispositivoIot.ACTIVO));
        assertThrows(IllegalArgumentException.class, () ->
                new DispositivoIot(1L, 10L, "esp32-01", null));
    }

    @Test
    void maquinaMonitoreadaUsaSinUmbralesPorDefectoYEvaluaLecturas() {
        var sinUmbrales = new MaquinaMonitoreada(10L, "MOT-001", null);
        assertEquals(UmbralesMotor.SIN_UMBRALES, sinUmbrales.umbrales());

        var conUmbrales = new MaquinaMonitoreada(
                10L, "MOT-001", new UmbralesMotor(new BigDecimal("65.00"), new BigDecimal("80.00"), new BigDecimal("70.00")));
        var lecturaAlta = new LecturaSensor(
                "esp32-mot-001", "MOT-001", new BigDecimal("66.00"), new BigDecimal("50.00"),
                T, T, OrigenLectura.ESP32, Map.of());

        assertFalse(sinUmbrales.evaluarFueraDeRango(lecturaAlta));
        assertTrue(conUmbrales.evaluarFueraDeRango(lecturaAlta));
    }

    @Test
    void rechazaMaquinaMonitoreadaOLecturaRegistradaInvalida() {
        assertThrows(IllegalArgumentException.class, () -> new MaquinaMonitoreada(0L, "MOT-001", null));
        assertThrows(IllegalArgumentException.class, () -> new MaquinaMonitoreada(1L, " ", null));

        var lectura = new LecturaSensor(
                "esp32-mot-001", "MOT-001", new BigDecimal("40.0"), null, T, T, OrigenLectura.ESP32, Map.of());
        assertThrows(IllegalArgumentException.class, () -> new LecturaRegistrada(0L, 1L, lectura, false));
        assertThrows(IllegalArgumentException.class, () -> new LecturaRegistrada(1L, 0L, lectura, false));
        assertThrows(IllegalArgumentException.class, () -> new LecturaRegistrada(1L, 1L, null, false));
    }
}

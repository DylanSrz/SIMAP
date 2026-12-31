package com.simap.core.lecturas.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaginaYLecturaActualTest {

    private static final Instant T = Instant.parse("2026-12-27T15:00:00Z");

    @Test
    void calculaMetadatosParaPaginaVacia() {
        var pagina = new PaginaLecturas(null, 0, 50, 0);

        assertTrue(pagina.elementos().isEmpty());
        assertEquals(0L, pagina.totalPaginas());
        assertFalse(pagina.tieneSiguiente());
        assertFalse(pagina.tieneAnterior());
    }

    @Test
    void calculaNavegacionEnPaginasInicialIntermediaFinalYFueraDeRango() {
        var lectura = lecturaRegistrada(1L);

        var primera = new PaginaLecturas(List.of(lectura, lectura), 0, 2, 5);
        assertEquals(3L, primera.totalPaginas());
        assertTrue(primera.tieneSiguiente());
        assertFalse(primera.tieneAnterior());

        var intermedia = new PaginaLecturas(List.of(lectura, lectura), 1, 2, 5);
        assertTrue(intermedia.tieneSiguiente());
        assertTrue(intermedia.tieneAnterior());

        var ultima = new PaginaLecturas(List.of(lectura), 2, 2, 5);
        assertFalse(ultima.tieneSiguiente());
        assertTrue(ultima.tieneAnterior());

        var limiteExacto = new PaginaLecturas(List.of(lectura, lectura), 0, 2, 2);
        assertEquals(1L, limiteExacto.totalPaginas());
        assertFalse(limiteExacto.tieneSiguiente());

        var paginaFueraDeRango = new PaginaLecturas(List.of(), 5, 2, 5);
        assertFalse(paginaFueraDeRango.tieneSiguiente());
        assertTrue(paginaFueraDeRango.tieneAnterior());
    }

    @Test
    void protegeInmutabilidadEInvariantesDePaginaLecturas() {
        var listaMutable = new ArrayList<>(List.of(lecturaRegistrada(1L)));
        var pagina = new PaginaLecturas(listaMutable, 0, 10, 1);
        listaMutable.clear();

        assertEquals(1, pagina.elementos().size());
        assertThrows(UnsupportedOperationException.class, () -> pagina.elementos().add(lecturaRegistrada(1L)));

        assertThrows(IllegalArgumentException.class, () -> new PaginaLecturas(List.of(), -1, 10, 0));
        assertThrows(IllegalArgumentException.class, () -> new PaginaLecturas(List.of(), 0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new PaginaLecturas(List.of(), 0, 201, 0));
        assertThrows(IllegalArgumentException.class, () -> new PaginaLecturas(List.of(), 0, 10, -1));
        assertThrows(IllegalArgumentException.class, () ->
                new PaginaLecturas(List.of(lecturaRegistrada(1L), lecturaRegistrada(1L)), 0, 1, 2));
        assertThrows(IllegalArgumentException.class, () ->
                new PaginaLecturas(List.of(lecturaRegistrada(1L)), 0, 10, 0));
    }

    @Test
    void modelaLecturaActualDelMotorConOSinLecturaYValidaCorrespondenciaDeMaquina() {
        var maquina = new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES);
        var sinLectura = new LecturaActualMotor(maquina, null);
        var conLectura = new LecturaActualMotor(maquina, lecturaRegistrada(1L));

        assertFalse(sinLectura.tieneLectura());
        assertTrue(conLectura.tieneLectura());

        assertThrows(IllegalArgumentException.class, () -> new LecturaActualMotor(null, null));
        assertThrows(IllegalArgumentException.class, () -> new LecturaActualMotor(maquina, lecturaRegistrada(2L)));
    }

    private static LecturaRegistrada lecturaRegistrada(long maquinaId) {
        var sensor = new LecturaSensor(
                "esp32-mot-001",
                "MOT-001",
                new BigDecimal("42.50"),
                new BigDecimal("58.00"),
                T,
                T.plusSeconds(1),
                OrigenLectura.ESP32,
                Map.of());
        return new LecturaRegistrada(maquinaId, 10L, sensor, false);
    }
}

package com.simap.core.lecturas.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ConsultaLecturasHistoricasTest {

    private static final Instant T1 = Instant.parse("2026-12-27T10:00:00Z");
    private static final Instant T2 = Instant.parse("2026-12-27T12:00:00Z");

    @Test
    void aplicaValoresPorDefectoYNormalizaCodigoInterno() {
        var consulta = ConsultaLecturasHistoricas.conValoresPorDefecto(
                "  MOT-001  ", null, null, null, null, null);

        assertEquals("MOT-001", consulta.codigoInterno());
        assertNull(consulta.desde());
        assertNull(consulta.hasta());
        assertEquals(ConsultaLecturasHistoricas.PAGINA_DEFECTO, consulta.pagina());
        assertEquals(ConsultaLecturasHistoricas.TAMANO_DEFECTO, consulta.tamano());
        assertEquals(OrdenLecturas.DESC, consulta.orden());
        assertEquals(0L, consulta.offset());
    }

    @Test
    void aceptaRangoCerradoAbiertoOExactoYCalculaOffsetSinDesbordamiento() {
        var exacto = new ConsultaLecturasHistoricas("MOT-001", T1, T1, 3, 25, OrdenLecturas.ASC);
        var soloDesde = new ConsultaLecturasHistoricas("MOT-001", T1, null, 0, 1, OrdenLecturas.DESC);
        var soloHasta = new ConsultaLecturasHistoricas("MOT-001", null, T2, 0, 200, null);
        var paginaGrande = new ConsultaLecturasHistoricas("MOT-001", T1, T2, Integer.MAX_VALUE, 200, OrdenLecturas.ASC);

        assertEquals(75L, exacto.offset());
        assertEquals(OrdenLecturas.DESC, soloHasta.orden());
        assertEquals(1, soloDesde.tamano());
        assertEquals((long) Integer.MAX_VALUE * 200L, paginaGrande.offset());
    }

    @Test
    void rechazaRangoConDesdePosteriorAHasta() {
        assertThrows(IllegalArgumentException.class, () ->
                new ConsultaLecturasHistoricas("MOT-001", T2, T1, 0, 50, OrdenLecturas.DESC));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void rechazaCodigoInternoAusenteOEnBlanco(String codigo) {
        assertThrows(IllegalArgumentException.class, () ->
                ConsultaLecturasHistoricas.conValoresPorDefecto(codigo, T1, T2, 0, 50, OrdenLecturas.DESC));
    }

    @Test
    void rechazaCodigoInternoQueSuperaLongitudMaxima() {
        String muyLargo = "M".repeat(LecturaSensor.LONGITUD_MAX_CODIGO_MOTOR + 1);
        assertThrows(IllegalArgumentException.class, () ->
                ConsultaLecturasHistoricas.normalizarCodigoInterno(muyLargo));
    }

    @Test
    void rechazaPaginaNegativaOTamanoFueraDeLimites() {
        assertThrows(IllegalArgumentException.class, () ->
                new ConsultaLecturasHistoricas("MOT-001", T1, T2, -1, 50, OrdenLecturas.DESC));
        assertThrows(IllegalArgumentException.class, () ->
                new ConsultaLecturasHistoricas("MOT-001", T1, T2, 0, 0, OrdenLecturas.DESC));
        assertThrows(IllegalArgumentException.class, () ->
                new ConsultaLecturasHistoricas("MOT-001", T1, T2, 0, -5, OrdenLecturas.DESC));
        assertThrows(IllegalArgumentException.class, () ->
                new ConsultaLecturasHistoricas("MOT-001", T1, T2, 0, ConsultaLecturasHistoricas.TAMANO_MAX + 1, OrdenLecturas.DESC));
    }

    @Test
    void parseaOrdenLecturasInsensibleAMayusculasYRechazaValoresDesconocidos() {
        assertEquals(OrdenLecturas.DESC, OrdenLecturas.desdeTexto(null));
        assertEquals(OrdenLecturas.DESC, OrdenLecturas.desdeTexto("   "));
        assertEquals(OrdenLecturas.ASC, OrdenLecturas.desdeTexto("asc"));
        assertEquals(OrdenLecturas.ASC, OrdenLecturas.desdeTexto("  ASC "));
        assertEquals(OrdenLecturas.DESC, OrdenLecturas.desdeTexto("desc"));
        assertThrows(IllegalArgumentException.class, () -> OrdenLecturas.desdeTexto("RECIENTES"));
    }
}

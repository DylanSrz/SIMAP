package com.simap.core.referencia.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MaquinaTest {

    @Test
    void sinManualNoCumpleElRequisito() {
        assertFalse(new Maquina("M1", 0).cumpleRequisitoDeManual());
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2})
    void conAlMenosUnManualCumpleElRequisito(int cantidad) {
        assertTrue(new Maquina("M1", cantidad).cumpleRequisitoDeManual());
    }

    @Test
    void rechazaCantidadesNegativas() {
        assertThrows(IllegalArgumentException.class, () -> new Maquina("M1", -1));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "  ")
    void requiereUnCodigo(String codigo) {
        assertThrows(IllegalArgumentException.class, () -> new Maquina(codigo, 1));
    }
}

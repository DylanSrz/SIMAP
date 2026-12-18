package com.simap.core.referencia.application;

import com.simap.core.referencia.domain.Maquina;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConsultarRequisitoManualServicioTest {

    private final Maquina maquina = new Maquina("M1", 0);
    private final ConsultarRequisitoManual consulta = new ConsultarRequisitoManualServicio(
            codigo -> Optional.of(maquina).filter(m -> m.codigo().equals(codigo)));

    @Test
    void devuelveElResultadoInclusoSiNoCumple() {
        var resultado = new ConsultarRequisitoManual.Resultado("M1", false);
        assertEquals(Optional.of(resultado), consulta.consultar("M1"));
    }

    @Test
    void distingueUnaMaquinaDesconocida() {
        assertTrue(consulta.consultar("M2").isEmpty());
    }
}

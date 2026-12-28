package com.simap.core.lecturas.application;

import com.simap.core.lecturas.domain.MaquinaMonitoreada;
import com.simap.core.lecturas.domain.UmbralesMotor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigurarUmbralesMotorServicioTest {

    private final RepositorioEnMemoria repositorio = new RepositorioEnMemoria();
    private final ConfigurarUmbralesMotor servicio = new ConfigurarUmbralesMotorServicio(repositorio);

    @Test
    void consultaYActualizaUmbralesDeMaquinaExistente() {
        repositorio.guardar(new MaquinaMonitoreada(1L, "MOT-001", UmbralesMotor.SIN_UMBRALES));
        var nuevos = new UmbralesMotor(new BigDecimal("68.00"), new BigDecimal("82.00"), new BigDecimal("78.00"));

        var actualizada = servicio.configurar(" MOT-001 ", nuevos);

        assertTrue(actualizada.isPresent());
        assertEquals(nuevos, actualizada.get().umbrales());
        assertEquals(actualizada, servicio.consultar("MOT-001"));
    }

    @Test
    void devuelveVacioCuandoLaMaquinaNoExiste() {
        var umbrales = new UmbralesMotor(new BigDecimal("70.00"), new BigDecimal("85.00"), new BigDecimal("80.00"));

        assertTrue(servicio.consultar("MOT-404").isEmpty());
        assertTrue(servicio.configurar("MOT-404", umbrales).isEmpty());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void rechazaCodigoInternoVacioONulo(String codigoInvalido) {
        var umbrales = new UmbralesMotor(new BigDecimal("70.00"), null, null);
        assertThrows(IllegalArgumentException.class, () -> servicio.consultar(codigoInvalido));
        assertThrows(IllegalArgumentException.class, () -> servicio.configurar(codigoInvalido, umbrales));
    }

    @Test
    void rechazaRepositorioOUmbralesNulos() {
        assertThrows(IllegalArgumentException.class, () -> new ConfigurarUmbralesMotorServicio(null));
        assertThrows(IllegalArgumentException.class, () -> servicio.configurar("MOT-001", null));
    }

    private static final class RepositorioEnMemoria implements RepositorioMaquinasLectura {
        private final Map<String, MaquinaMonitoreada> maquinas = new HashMap<>();

        void guardar(MaquinaMonitoreada maquina) {
            maquinas.put(maquina.codigoInterno(), maquina);
        }

        @Override
        public Optional<MaquinaMonitoreada> buscarPorCodigoInterno(String codigoInterno) {
            return Optional.ofNullable(maquinas.get(codigoInterno));
        }

        @Override
        public Optional<MaquinaMonitoreada> actualizarUmbrales(String codigoInterno, UmbralesMotor umbrales) {
            var actual = maquinas.get(codigoInterno);
            if (actual == null) {
                return Optional.empty();
            }
            var actualizada = new MaquinaMonitoreada(actual.id(), actual.codigoInterno(), umbrales);
            maquinas.put(codigoInterno, actualizada);
            return Optional.of(actualizada);
        }
    }
}

package com.simap.core.lecturas.application;

import com.simap.core.lecturas.domain.EstadoMaquina;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigurarUmbralesMotorServicioTest {

    private final RepositorioEnMemoria repositorio = new RepositorioEnMemoria();
    private final ConfigurarUmbralesMotor servicio = new ConfigurarUmbralesMotorServicio(repositorio);

    @Test
    void consultaYActualizaTodosLosUmbralesDeMaquinaExistente() {
        repositorio.guardar(new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES));
        var cambio = new ConfigurarUmbralesMotor.CambioUmbrales(
                true, new BigDecimal("68.00"),
                true, new BigDecimal("82.00"),
                true, new BigDecimal("78.00"));

        var actualizada = servicio.configurar(" MOT-001 ", cambio);

        assertTrue(actualizada.isPresent());
        assertEquals(
                new UmbralesMotor(new BigDecimal("68.00"), new BigDecimal("82.00"), new BigDecimal("78.00")),
                actualizada.get().umbrales());
        assertEquals(actualizada, servicio.consultar("MOT-001"));
    }

    @Test
    void conservaCamposOmitidosYBorraSoloLosEnviadosExplicitamenteComoNull() {
        var iniciales = new UmbralesMotor(new BigDecimal("70.00"), new BigDecimal("85.00"), new BigDecimal("75.00"));
        repositorio.guardar(new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, iniciales));

        var soloHumedad = new ConfigurarUmbralesMotor.CambioUmbrales(
                false, null,
                false, null,
                true, new BigDecimal("80.00"));
        var trasActualizarHumedad = servicio.configurar("MOT-001", soloHumedad).orElseThrow();
        assertEquals(new BigDecimal("70.00"), trasActualizarHumedad.umbrales().temperaturaAlertaC());
        assertEquals(new BigDecimal("85.00"), trasActualizarHumedad.umbrales().temperaturaCriticaC());
        assertEquals(new BigDecimal("80.00"), trasActualizarHumedad.umbrales().humedadMaximaPct());

        var borrarAlerta = new ConfigurarUmbralesMotor.CambioUmbrales(
                true, null,
                false, null,
                false, null);
        var trasBorrarAlerta = servicio.configurar("MOT-001", borrarAlerta).orElseThrow();
        assertNull(trasBorrarAlerta.umbrales().temperaturaAlertaC());
        assertEquals(new BigDecimal("85.00"), trasBorrarAlerta.umbrales().temperaturaCriticaC());
        assertEquals(new BigDecimal("80.00"), trasBorrarAlerta.umbrales().humedadMaximaPct());
    }

    @Test
    void rechazaCambioParcialInconsistenteConUmbralesExistentes() {
        var iniciales = new UmbralesMotor(new BigDecimal("70.00"), new BigDecimal("85.00"), new BigDecimal("75.00"));
        repositorio.guardar(new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, iniciales));

        var alertaMayorQueCriticaActual = new ConfigurarUmbralesMotor.CambioUmbrales(
                true, new BigDecimal("90.00"),
                false, null,
                false, null);

        assertThrows(IllegalArgumentException.class, () -> servicio.configurar("MOT-001", alertaMayorQueCriticaActual));
    }

    @Test
    void rechazaCambioSinNingunCampoMarcadoParaActualizar() {
        assertThrows(IllegalArgumentException.class, () -> new ConfigurarUmbralesMotor.CambioUmbrales(
                false, null, false, null, false, null));
    }

    @Test
    void devuelveVacioCuandoLaMaquinaNoExiste() {
        var cambio = new ConfigurarUmbralesMotor.CambioUmbrales(
                true, new BigDecimal("70.00"),
                true, new BigDecimal("85.00"),
                true, new BigDecimal("80.00"));

        assertTrue(servicio.consultar("MOT-404").isEmpty());
        assertTrue(servicio.configurar("MOT-404", cambio).isEmpty());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void rechazaCodigoInternoVacioONulo(String codigoInvalido) {
        var cambio = new ConfigurarUmbralesMotor.CambioUmbrales(
                true, new BigDecimal("70.00"), false, null, false, null);
        assertThrows(IllegalArgumentException.class, () -> servicio.consultar(codigoInvalido));
        assertThrows(IllegalArgumentException.class, () -> servicio.configurar(codigoInvalido, cambio));
    }

    @Test
    void rechazaRepositorioOCambioNulo() {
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
            var actualizada = new MaquinaMonitoreada(actual.id(), actual.codigoInterno(), actual.estado(), umbrales);
            maquinas.put(codigoInterno, actualizada);
            return Optional.of(actualizada);
        }
    }
}

package com.simap.core.lecturas.application;

import com.simap.core.lecturas.domain.LecturaSensor;
import com.simap.core.lecturas.domain.OrigenLectura;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProcesarLecturaMqttServicioTest {

    private static final Instant T1 = Instant.parse("2026-12-22T15:30:00Z");
    private static final Instant T2 = Instant.parse("2026-12-22T15:30:05Z");

    private final AlmacenEnPrueba almacen = new AlmacenEnPrueba();
    private final ProcesarLecturaMqtt servicio = new ProcesarLecturaMqttServicio(almacen);

    @Test
    void aceptaYRegistraUnaLecturaValida() {
        var lectura = lectura("esp32-mot-001", "MOT-001", T1);

        var resultado = servicio.procesar("MOT-001", lectura);

        assertEquals(ProcesarLecturaMqtt.Estado.ACEPTADA, resultado.estado());
        assertEquals(List.of(lectura), almacen.listarRecientes());
    }

    @Test
    void ignoraReentregaDuplicadaDeQos1() {
        var lectura = lectura("esp32-mot-001", "MOT-001", T1);

        var primero = servicio.procesar("MOT-001", lectura);
        var segundo = servicio.procesar("MOT-001", lectura);

        assertEquals(ProcesarLecturaMqtt.Estado.ACEPTADA, primero.estado());
        assertEquals(ProcesarLecturaMqtt.Estado.DUPLICADA, segundo.estado());
        assertEquals(1, almacen.listarRecientes().size());
    }

    @Test
    void aceptaLecturasDelMismoDispositivoConDistintoTimestamp() {
        var primera = lectura("esp32-mot-001", "MOT-001", T1);
        var segunda = lectura("esp32-mot-001", "MOT-001", T2);

        assertEquals(ProcesarLecturaMqtt.Estado.ACEPTADA, servicio.procesar("MOT-001", primera).estado());
        assertEquals(ProcesarLecturaMqtt.Estado.ACEPTADA, servicio.procesar("MOT-001", segunda).estado());
        assertEquals(2, almacen.listarRecientes().size());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"MOT-999", "mot-001"})
    void rechazaLecturaSiCodigoDelTopicoNoCoincide(String codigoTopico) {
        var lectura = lectura("esp32-mot-001", "MOT-001", T1);

        var resultado = servicio.procesar(codigoTopico, lectura);

        assertEquals(ProcesarLecturaMqtt.Estado.RECHAZADA_TOPICO_INCONSISTENTE, resultado.estado());
        assertEquals(0, almacen.listarRecientes().size());
    }

    @Test
    void rechazaDependenciaOLecturaNula() {
        assertThrows(IllegalArgumentException.class, () -> new ProcesarLecturaMqttServicio(null));
        assertThrows(IllegalArgumentException.class, () -> servicio.procesar("MOT-001", null));
    }

    private static LecturaSensor lectura(String deviceId, String codigoMotor, Instant registradoEn) {
        return new LecturaSensor(
                deviceId,
                codigoMotor,
                new BigDecimal("28.5"),
                new BigDecimal("61.0"),
                registradoEn,
                registradoEn.plusSeconds(1),
                OrigenLectura.ESP32,
                Map.of());
    }

    private static final class AlmacenEnPrueba implements AlmacenLecturas {
        private final Set<LecturaSensor.ClaveIdempotencia> claves = new HashSet<>();
        private final List<LecturaSensor> guardadas = new ArrayList<>();

        @Override
        public boolean registrarSiNoExiste(LecturaSensor lectura) {
            if (!claves.add(lectura.claveIdempotencia())) {
                return false;
            }
            guardadas.add(lectura);
            return true;
        }

        @Override
        public List<LecturaSensor> listarRecientes() {
            return List.copyOf(guardadas);
        }
    }
}

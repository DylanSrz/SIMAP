package com.simap.core.lecturas.application;

import com.simap.core.lecturas.domain.DispositivoIot;
import com.simap.core.lecturas.domain.EstadoDispositivoIot;
import com.simap.core.lecturas.domain.EstadoMaquina;
import com.simap.core.lecturas.domain.LecturaRegistrada;
import com.simap.core.lecturas.domain.LecturaSensor;
import com.simap.core.lecturas.domain.MaquinaMonitoreada;
import com.simap.core.lecturas.domain.OrigenLectura;
import com.simap.core.lecturas.domain.UmbralesMotor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProcesarLecturaMqttServicioTest {

    private static final Instant T1 = Instant.parse("2026-12-27T15:30:00Z");
    private static final Instant T2 = Instant.parse("2026-12-27T15:30:05Z");

    private MaquinasEnPrueba maquinas;
    private DispositivosEnPrueba dispositivos;
    private LecturasEnPrueba lecturas;
    private List<LecturaRegistrada> publicadasEnVivo;
    private ProcesarLecturaMqtt servicio;

    @BeforeEach
    void preparar() {
        maquinas = new MaquinasEnPrueba();
        dispositivos = new DispositivosEnPrueba();
        lecturas = new LecturasEnPrueba();
        publicadasEnVivo = new ArrayList<>();
        servicio = new ProcesarLecturaMqttServicio(maquinas, dispositivos, lecturas, publicadasEnVivo::add);
    }

    @Test
    void aceptaYRegistraLecturaValidaParaMaquinaActivaSinUmbrales() {
        maquinas.registrar(new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES));
        var lectura = lectura("esp32-mot-001", "MOT-001", "68.4", "54.2", T1);

        var resultado = servicio.procesar("MOT-001", lectura);

        assertEquals(ProcesarLecturaMqtt.Estado.ACEPTADA, resultado.estado());
        assertFalse(resultado.fueraDeRango());
        assertEquals(1, lecturas.guardadas.size());
        assertFalse(lecturas.guardadas.getFirst().fueraDeRango());
        assertEquals(1L, lecturas.guardadas.getFirst().maquinaId());
        assertEquals(1, dispositivos.actualizacionesActividad);
        assertEquals(1, publicadasEnVivo.size());
        assertEquals(lecturas.guardadas.getFirst(), publicadasEnVivo.getFirst());
    }

    @Test
    void aceptaLecturaParaMaquinaEnMantenimiento() {
        maquinas.registrar(
                new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.EN_MANTENIMIENTO, UmbralesMotor.SIN_UMBRALES));

        var resultado = servicio.procesar("MOT-001", lectura("esp32-mot-001", "MOT-001", "40.0", "50.0", T1));

        assertEquals(ProcesarLecturaMqtt.Estado.ACEPTADA, resultado.estado());
        assertEquals(1, lecturas.guardadas.size());
    }

    @ParameterizedTest
    @EnumSource(value = EstadoMaquina.class, names = {"PENDIENTE_ACTIVACION", "FUERA_DE_SERVICIO"})
    void rechazaLecturaDeMaquinaNoOperativaSinRegistrarDispositivo(EstadoMaquina estadoNoOperativo) {
        maquinas.registrar(new MaquinaMonitoreada(1L, "MOT-001", estadoNoOperativo, UmbralesMotor.SIN_UMBRALES));

        var resultado = servicio.procesar("MOT-001", lectura("esp32-mot-001", "MOT-001", "40.0", "50.0", T1));

        assertEquals(ProcesarLecturaMqtt.Estado.RECHAZADA_MAQUINA_NO_OPERATIVA, resultado.estado());
        assertTrue(lecturas.guardadas.isEmpty());
        assertTrue(dispositivos.porIdentificador.isEmpty());
    }

    @Test
    void marcaLecturaFueraDeRangoCuandoSuperaUmbralesDeLaMaquina() {
        var umbrales = new UmbralesMotor(new BigDecimal("70.00"), new BigDecimal("85.00"), new BigDecimal("75.00"));
        maquinas.registrar(new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, umbrales));

        var normal = servicio.procesar("MOT-001", lectura("esp32-mot-001", "MOT-001", "70.001", "75.004", T1));
        var alertaTemp = servicio.procesar("MOT-001", lectura("esp32-mot-001", "MOT-001", "72.50", "50.00", T2));
        var alertaHum = servicio.procesar("MOT-001", lectura("esp32-mot-001", "MOT-001", "55.00", "80.00", T2.plusSeconds(5)));

        assertEquals(ProcesarLecturaMqtt.Estado.ACEPTADA, normal.estado());
        assertFalse(normal.fueraDeRango());
        assertFalse(lecturas.guardadas.get(0).fueraDeRango());

        assertEquals(ProcesarLecturaMqtt.Estado.ACEPTADA, alertaTemp.estado());
        assertTrue(alertaTemp.fueraDeRango());
        assertTrue(lecturas.guardadas.get(1).fueraDeRango());

        assertEquals(ProcesarLecturaMqtt.Estado.ACEPTADA, alertaHum.estado());
        assertTrue(alertaHum.fueraDeRango());
        assertTrue(lecturas.guardadas.get(2).fueraDeRango());
    }

    @Test
    void rechazaLecturaDeMaquinaDesconocidaSinGuardarNiRegistrarDispositivo() {
        var lectura = lectura("esp32-mot-999", "MOT-999", "30.0", "50.0", T1);

        var resultado = servicio.procesar("MOT-999", lectura);

        assertEquals(ProcesarLecturaMqtt.Estado.RECHAZADA_MAQUINA_DESCONOCIDA, resultado.estado());
        assertTrue(lecturas.guardadas.isEmpty());
        assertTrue(dispositivos.porIdentificador.isEmpty());
    }

    @Test
    void rechazaSiElDispositivoPerteneceAOtraMaquina() {
        maquinas.registrar(new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES));
        maquinas.registrar(new MaquinaMonitoreada(2L, "MOT-002", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES));
        dispositivos.precargar(new DispositivoIot(10L, 2L, "esp32-mot-002", EstadoDispositivoIot.ACTIVO));

        var resultado = servicio.procesar("MOT-001", lectura("esp32-mot-002", "MOT-001", "35.0", "50.0", T1));

        assertEquals(ProcesarLecturaMqtt.Estado.RECHAZADA_DISPOSITIVO_INCONSISTENTE, resultado.estado());
        assertTrue(lecturas.guardadas.isEmpty());
    }

    @Test
    void rechazaSiElDispositivoEstaInactivo() {
        maquinas.registrar(new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES));
        dispositivos.precargar(new DispositivoIot(10L, 1L, "esp32-mot-001", EstadoDispositivoIot.INACTIVO));

        var resultado = servicio.procesar("MOT-001", lectura("esp32-mot-001", "MOT-001", "35.0", "50.0", T1));

        assertEquals(ProcesarLecturaMqtt.Estado.RECHAZADA_DISPOSITIVO_INACTIVO, resultado.estado());
        assertTrue(lecturas.guardadas.isEmpty());
    }

    @Test
    void aceptaLecturaDeDispositivoDesconectadoYActualizaSuActividad() {
        maquinas.registrar(new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES));
        dispositivos.precargar(new DispositivoIot(10L, 1L, "esp32-mot-001", EstadoDispositivoIot.DESCONECTADO));

        var resultado = servicio.procesar("MOT-001", lectura("esp32-mot-001", "MOT-001", "35.0", "50.0", T1));

        assertEquals(ProcesarLecturaMqtt.Estado.ACEPTADA, resultado.estado());
        assertEquals(1, lecturas.guardadas.size());
        assertEquals(1, dispositivos.actualizacionesActividad);
    }

    @Test
    void ignoraReentregaDuplicadaDeQos1() {
        maquinas.registrar(new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES));
        var lectura = lectura("esp32-mot-001", "MOT-001", "28.5", "61.0", T1);

        var primero = servicio.procesar("MOT-001", lectura);
        var segundo = servicio.procesar("MOT-001", lectura);

        assertEquals(ProcesarLecturaMqtt.Estado.ACEPTADA, primero.estado());
        assertEquals(ProcesarLecturaMqtt.Estado.DUPLICADA, segundo.estado());
        assertEquals(1, lecturas.guardadas.size());
        assertEquals(1, publicadasEnVivo.size());
    }

    @Test
    void aceptaLecturasDelMismoDispositivoConDistintoTimestamp() {
        maquinas.registrar(new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES));

        assertEquals(ProcesarLecturaMqtt.Estado.ACEPTADA,
                servicio.procesar("MOT-001", lectura("esp32-mot-001", "MOT-001", "28.5", "61.0", T1)).estado());
        assertEquals(ProcesarLecturaMqtt.Estado.ACEPTADA,
                servicio.procesar("MOT-001", lectura("esp32-mot-001", "MOT-001", "29.0", "60.0", T2)).estado());
        assertEquals(2, lecturas.guardadas.size());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"MOT-999", "mot-001"})
    void rechazaLecturaSiCodigoDelTopicoNoCoincide(String codigoTopico) {
        maquinas.registrar(new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES));
        var lectura = lectura("esp32-mot-001", "MOT-001", "28.5", "61.0", T1);

        var resultado = servicio.procesar(codigoTopico, lectura);

        assertEquals(ProcesarLecturaMqtt.Estado.RECHAZADA_TOPICO_INCONSISTENTE, resultado.estado());
        assertTrue(lecturas.guardadas.isEmpty());
    }

    @Test
    void noPublicaEnVivoSiFallaRegistroDeActividad() {
        maquinas.registrar(new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES));
        var dispositivosConFallo = new RepositorioDispositivosIot() {
            @Override
            public Optional<DispositivoIot> buscarPorIdentificador(String identificadorDispositivo) {
                return dispositivos.buscarPorIdentificador(identificadorDispositivo);
            }

            @Override
            public DispositivoIot registrarSiNoExiste(long maquinaId, String identificadorDispositivo, Instant conectadoEn) {
                return dispositivos.registrarSiNoExiste(maquinaId, identificadorDispositivo, conectadoEn);
            }

            @Override
            public void registrarActividad(long dispositivoId, Instant conectadoEn) {
                throw new IllegalStateException("Fallo simulado de actividad");
            }
        };
        var servicioConFallo = new ProcesarLecturaMqttServicio(
                maquinas, dispositivosConFallo, lecturas, publicadasEnVivo::add);

        assertThrows(IllegalStateException.class,
                () -> servicioConFallo.procesar("MOT-001", lectura("esp32-mot-001", "MOT-001", "28.5", "61.0", T1)));
        assertTrue(publicadasEnVivo.isEmpty());
    }

    @Test
    void rechazaDependenciasOLecturaNula() {
        assertThrows(IllegalArgumentException.class,
                () -> new ProcesarLecturaMqttServicio(null, dispositivos, lecturas, publicadasEnVivo::add));
        assertThrows(IllegalArgumentException.class,
                () -> new ProcesarLecturaMqttServicio(maquinas, null, lecturas, publicadasEnVivo::add));
        assertThrows(IllegalArgumentException.class,
                () -> new ProcesarLecturaMqttServicio(maquinas, dispositivos, null, publicadasEnVivo::add));
        assertThrows(IllegalArgumentException.class,
                () -> new ProcesarLecturaMqttServicio(maquinas, dispositivos, lecturas, null));
        assertThrows(IllegalArgumentException.class,
                () -> servicio.procesar("MOT-001", null));
    }

    private static LecturaSensor lectura(
            String deviceId,
            String codigoMotor,
            String tempC,
            String humPct,
            Instant registradoEn) {
        return new LecturaSensor(
                deviceId,
                codigoMotor,
                new BigDecimal(tempC),
                new BigDecimal(humPct),
                registradoEn,
                registradoEn.plusSeconds(1),
                OrigenLectura.ESP32,
                Map.of());
    }

    private static final class MaquinasEnPrueba implements RepositorioMaquinasLectura {
        private final Map<String, MaquinaMonitoreada> porCodigo = new HashMap<>();

        void registrar(MaquinaMonitoreada maquina) {
            porCodigo.put(maquina.codigoInterno(), maquina);
        }

        @Override
        public Optional<MaquinaMonitoreada> buscarPorCodigoInterno(String codigoInterno) {
            return Optional.ofNullable(porCodigo.get(codigoInterno));
        }

        @Override
        public Optional<MaquinaMonitoreada> actualizarUmbrales(String codigoInterno, UmbralesMotor umbrales) {
            var actual = porCodigo.get(codigoInterno);
            if (actual == null) {
                return Optional.empty();
            }
            var actualizada = new MaquinaMonitoreada(actual.id(), actual.codigoInterno(), actual.estado(), umbrales);
            porCodigo.put(codigoInterno, actualizada);
            return Optional.of(actualizada);
        }
    }

    private static final class DispositivosEnPrueba implements RepositorioDispositivosIot {
        private final AtomicLong secuencia = new AtomicLong(100);
        private final Map<String, DispositivoIot> porIdentificador = new HashMap<>();
        private int actualizacionesActividad = 0;

        void precargar(DispositivoIot dispositivo) {
            porIdentificador.put(dispositivo.identificadorDispositivo(), dispositivo);
        }

        @Override
        public Optional<DispositivoIot> buscarPorIdentificador(String identificadorDispositivo) {
            return Optional.ofNullable(porIdentificador.get(identificadorDispositivo));
        }

        @Override
        public DispositivoIot registrarSiNoExiste(long maquinaId, String identificadorDispositivo, Instant conectadoEn) {
            return porIdentificador.computeIfAbsent(
                    identificadorDispositivo,
                    id -> new DispositivoIot(secuencia.incrementAndGet(), maquinaId, id, EstadoDispositivoIot.ACTIVO));
        }

        @Override
        public void registrarActividad(long dispositivoId, Instant conectadoEn) {
            actualizacionesActividad++;
        }
    }

    private static final class LecturasEnPrueba implements RepositorioLecturas {
        private final Set<String> claves = new HashSet<>();
        private final List<LecturaRegistrada> guardadas = new ArrayList<>();

        @Override
        public boolean guardarSiNoExiste(LecturaRegistrada lectura) {
            String clave = lectura.dispositivoIotId() + "|" + lectura.lectura().registradoEn();
            if (!claves.add(clave)) {
                return false;
            }
            guardadas.add(lectura);
            return true;
        }

        @Override
        public List<LecturaRegistrada> listarRecientes(int limite) {
            return List.copyOf(guardadas);
        }
    }
}

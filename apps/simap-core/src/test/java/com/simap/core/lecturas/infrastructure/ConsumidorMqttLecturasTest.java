package com.simap.core.lecturas.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.simap.core.lecturas.application.ProcesarLecturaMqtt;
import com.simap.core.lecturas.application.ProcesarLecturaMqttServicio;
import com.simap.core.lecturas.application.PublicadorLecturasEnVivo;
import com.simap.core.lecturas.application.RepositorioDispositivosIot;
import com.simap.core.lecturas.application.RepositorioLecturas;
import com.simap.core.lecturas.application.RepositorioMaquinasLectura;
import com.simap.core.lecturas.domain.DispositivoIot;
import com.simap.core.lecturas.domain.EstadoDispositivoIot;
import com.simap.core.lecturas.domain.EstadoMaquina;
import com.simap.core.lecturas.domain.LecturaRegistrada;
import com.simap.core.lecturas.domain.MaquinaMonitoreada;
import com.simap.core.lecturas.domain.OrigenLectura;
import com.simap.core.lecturas.domain.UmbralesMotor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.integration.mqtt.support.MqttHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(OutputCaptureExtension.class)
class ConsumidorMqttLecturasTest {

    private static final Instant AHORA = Instant.parse("2026-12-27T16:00:00Z");

    private MaquinasMemoria maquinas;
    private DispositivosMemoria dispositivos;
    private LecturasMemoria lecturas;
    private ConsumidorMqttLecturas consumidor;

    @BeforeEach
    void preparar() {
        maquinas = new MaquinasMemoria();
        maquinas.registrar(new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES));
        dispositivos = new DispositivosMemoria();
        lecturas = new LecturasMemoria();
        consumidor = new ConsumidorMqttLecturas(
                new ProcesarLecturaMqttServicio(maquinas, dispositivos, lecturas, PublicadorLecturasEnVivo.SIN_ACCION),
                new ObjectMapper(),
                Clock.fixed(AHORA, ZoneOffset.UTC),
                ConsumidorMqttLecturas.TOPICO_POR_DEFECTO);
    }

    @Test
    void procesaMensajeValidoDeEsp32() {
        String json = """
                {
                  "deviceId": "esp32-mot-001",
                  "codigoMotor": "MOT-001",
                  "temperaturaC": 29.4,
                  "humedadRelativaPct": 63.5,
                  "timestamp": "2026-12-27T15:59:58Z",
                  "origen": "ESP32",
                  "extra": {"rssi": -58}
                }
                """;

        consumidor.consumir(mensaje("simap/maquinas/MOT-001/lecturas", json));

        assertEquals(1, lecturas.guardadas.size());
        var registrada = lecturas.guardadas.getFirst();
        assertFalse(registrada.fueraDeRango());
        var lectura = registrada.lectura();
        assertEquals("esp32-mot-001", lectura.deviceId());
        assertEquals("MOT-001", lectura.codigoMotor());
        assertEquals(new BigDecimal("29.40"), lectura.temperaturaC());
        assertEquals(new BigDecimal("63.50"), lectura.humedadRelativaPct());
        assertEquals(Instant.parse("2026-12-27T15:59:58Z"), lectura.registradoEn());
        assertEquals(AHORA, lectura.recibidoEn());
        assertEquals(OrigenLectura.ESP32, lectura.origen());
        assertEquals(-58, lectura.extra().get("rssi"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-12-27T15:59:58+00:00", "2026-12-27T10:59:58-05:00"})
    void aceptaTimestampIso8601ConOffsetExplicitoYNormalizaAUtc(String timestamp) {
        String json = """
                {
                  "deviceId": "simulador-01",
                  "codigoMotor": "MOT-001",
                  "temperaturaC": 45.2,
                  "humedadRelativaPct": 60.0,
                  "timestamp": "%s",
                  "origen": "SIMULADOR"
                }
                """.formatted(timestamp);

        consumidor.consumir(mensaje("simap/maquinas/MOT-001/lecturas", json));

        assertEquals(1, lecturas.guardadas.size());
        assertEquals(Instant.parse("2026-12-27T15:59:58Z"), lecturas.guardadas.getFirst().lectura().registradoEn());
    }

    @Test
    void derivaElPatronDesdeElTopicoConfigurado() {
        maquinas.registrar(new MaquinaMonitoreada(2L, "MOT-002", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES));
        var lecturasPersonalizadas = new LecturasMemoria();
        var consumidorPersonalizado = new ConsumidorMqttLecturas(
                new ProcesarLecturaMqttServicio(
                        maquinas, new DispositivosMemoria(), lecturasPersonalizadas, PublicadorLecturasEnVivo.SIN_ACCION),
                new ObjectMapper(),
                Clock.fixed(AHORA, ZoneOffset.UTC),
                "qa.simap/motores/+/telemetria");

        String json = """
                {
                  "deviceId": "esp32-mot-002",
                  "codigoMotor": "MOT-002",
                  "temperaturaC": 30.0,
                  "humedadRelativaPct": 55.0,
                  "timestamp": "2026-12-27T15:59:58Z",
                  "origen": "ESP32"
                }
                """;

        consumidorPersonalizado.consumir(mensaje("qa.simap/motores/MOT-002/telemetria", json));
        consumidorPersonalizado.consumir(mensaje("simap/maquinas/MOT-002/lecturas", json));

        assertEquals(1, lecturasPersonalizadas.guardadas.size());
        assertEquals("MOT-002", lecturasPersonalizadas.guardadas.getFirst().lectura().codigoMotor());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "simap/maquinas/lecturas", "simap/+/+/lecturas", "simap/maquinas/#"})
    void rechazaTopicoConfiguradoSinUnicoComodinDeMotor(String topicoInvalido) {
        assertThrows(IllegalArgumentException.class, () -> ConsumidorMqttLecturas.compilarPatronTopico(topicoInvalido));
    }

    @Test
    void usaMarcaTemporalDelServidorCuandoEsp32NoTieneNtp() {
        String json = """
                {
                  "deviceId": "esp32-mot-001",
                  "codigoMotor": "MOT-001",
                  "temperaturaC": 27.1,
                  "humedadRelativaPct": 58.0,
                  "timestamp": null,
                  "origen": "ESP32"
                }
                """;

        consumidor.consumir(mensaje("simap/maquinas/MOT-001/lecturas", json));

        assertEquals(1, lecturas.guardadas.size());
        assertEquals(AHORA, lecturas.guardadas.getFirst().lectura().registradoEn());
    }

    @Test
    void descartaYRegistraEnLogMensajeConJsonInvalido(CapturedOutput salida) {
        consumidor.consumir(mensaje("simap/maquinas/MOT-001/lecturas", "{no-es-json"));

        assertTrue(lecturas.guardadas.isEmpty());
        assertThat(salida.getOut()).contains("Mensaje MQTT descartado", "JSON inválido");
    }

    @Test
    void descartaYRegistraEnLogDeviceIdQueSuperaLimiteDe100Caracteres(CapturedOutput salida) {
        String json = """
                {
                  "deviceId": "%s",
                  "codigoMotor": "MOT-001",
                  "temperaturaC": 27.1,
                  "humedadRelativaPct": 58.0,
                  "timestamp": "2026-12-27T15:59:58Z",
                  "origen": "ESP32"
                }
                """.formatted("d".repeat(101));

        consumidor.consumir(mensaje("simap/maquinas/MOT-001/lecturas", json));

        assertTrue(lecturas.guardadas.isEmpty());
        assertThat(salida.getOut()).contains("Mensaje MQTT descartado", "100 caracteres");
    }

    @Test
    void descartaYRegistraEnLogMensajeDeMaquinaDesconocida(CapturedOutput salida) {
        String json = """
                {
                  "deviceId": "esp32-mot-999",
                  "codigoMotor": "MOT-999",
                  "temperaturaC": 27.1,
                  "humedadRelativaPct": 58.0,
                  "timestamp": "2026-12-27T15:59:58Z",
                  "origen": "ESP32"
                }
                """;

        consumidor.consumir(mensaje("simap/maquinas/MOT-999/lecturas", json));

        assertTrue(lecturas.guardadas.isEmpty());
        assertThat(salida.getOut()).contains("Lectura MQTT descartada", "MOT-999");
    }

    @Test
    void descartaYRegistraEnLogMensajeDeMaquinaNoOperativa(CapturedOutput salida) {
        maquinas.registrar(new MaquinaMonitoreada(
                3L, "MOT-003", EstadoMaquina.PENDIENTE_ACTIVACION, UmbralesMotor.SIN_UMBRALES));
        String json = """
                {
                  "deviceId": "esp32-mot-003",
                  "codigoMotor": "MOT-003",
                  "temperaturaC": 27.1,
                  "humedadRelativaPct": 58.0,
                  "timestamp": "2026-12-27T15:59:58Z",
                  "origen": "ESP32"
                }
                """;

        consumidor.consumir(mensaje("simap/maquinas/MOT-003/lecturas", json));

        assertTrue(lecturas.guardadas.isEmpty());
        assertThat(salida.getOut()).contains("Lectura MQTT descartada", "PENDIENTE_ACTIVACION");
    }

    @Test
    void marcaYRegistraAdvertenciaCuandoLaLecturaSuperaUmbrales(CapturedOutput salida) {
        maquinas.actualizarUmbrales(
                "MOT-001",
                new UmbralesMotor(new BigDecimal("60.00"), new BigDecimal("80.00"), new BigDecimal("70.00")));
        String json = """
                {
                  "deviceId": "esp32-mot-001",
                  "codigoMotor": "MOT-001",
                  "temperaturaC": 75.5,
                  "humedadRelativaPct": 50.0,
                  "timestamp": "2026-12-27T15:59:58Z",
                  "origen": "ESP32"
                }
                """;

        consumidor.consumir(mensaje("simap/maquinas/MOT-001/lecturas", json));

        assertEquals(1, lecturas.guardadas.size());
        assertTrue(lecturas.guardadas.getFirst().fueraDeRango());
        assertThat(salida.getOut()).contains("fuera de rango");
    }

    @Test
    void propagaErrorTemporalDeBaseDeDatosConTrazabilidadDeLectura(CapturedOutput salida) {
        ProcesarLecturaMqtt falloTemporal = (codigo, lectura) -> {
            throw new DataAccessResourceFailureException("PostgreSQL no disponible");
        };
        var consumidorConFallo = new ConsumidorMqttLecturas(
                falloTemporal,
                new ObjectMapper(),
                Clock.fixed(AHORA, ZoneOffset.UTC),
                ConsumidorMqttLecturas.TOPICO_POR_DEFECTO);
        String json = """
                {
                  "deviceId": "esp32-mot-001",
                  "codigoMotor": "MOT-001",
                  "temperaturaC": 32.0,
                  "humedadRelativaPct": 55.0,
                  "timestamp": "2026-12-27T15:59:58Z",
                  "origen": "ESP32"
                }
                """;

        assertThrows(
                DataAccessResourceFailureException.class,
                () -> consumidorConFallo.consumir(mensaje("simap/maquinas/MOT-001/lecturas", json)));
        assertThat(salida.getOut())
                .contains("Error temporal de base de datos")
                .contains("esp32-mot-001")
                .contains("2026-12-27T15:59:58Z");
    }

    @Test
    void descartaViolacionDeIntegridadSinPropagarYDejaTrazaEnLog(CapturedOutput salida) {
        ProcesarLecturaMqtt falloIntegridad = (codigo, lectura) -> {
            throw new DataIntegrityViolationException("Restricción violada");
        };
        var consumidorConFallo = new ConsumidorMqttLecturas(
                falloIntegridad,
                new ObjectMapper(),
                Clock.fixed(AHORA, ZoneOffset.UTC),
                ConsumidorMqttLecturas.TOPICO_POR_DEFECTO);
        String json = """
                {
                  "deviceId": "esp32-mot-001",
                  "codigoMotor": "MOT-001",
                  "temperaturaC": 32.0,
                  "humedadRelativaPct": 55.0,
                  "timestamp": "2026-12-27T15:59:58Z",
                  "origen": "ESP32"
                }
                """;

        consumidorConFallo.consumir(mensaje("simap/maquinas/MOT-001/lecturas", json));

        assertThat(salida.getOut())
                .contains("violación de integridad")
                .contains("esp32-mot-001")
                .contains("2026-12-27T15:59:58Z");
    }

    @Test
    void descartaMensajeConTopicoNoReconocido(CapturedOutput salida) {
        String json = """
                {
                  "deviceId": "esp32-mot-001",
                  "codigoMotor": "MOT-001",
                  "temperaturaC": 27.1,
                  "humedadRelativaPct": 58.0,
                  "timestamp": "2026-12-27T15:59:58Z",
                  "origen": "ESP32"
                }
                """;

        consumidor.consumir(mensaje("otro/topico/MOT-001", json));

        assertTrue(lecturas.guardadas.isEmpty());
        assertThat(salida.getOut()).contains("tópico no reconocido");
    }

    @Test
    void descartaMensajeSiCodigoMotorNoCoincideConElTopico(CapturedOutput salida) {
        String json = """
                {
                  "deviceId": "esp32-mot-001",
                  "codigoMotor": "MOT-002",
                  "temperaturaC": 27.1,
                  "humedadRelativaPct": 58.0,
                  "timestamp": "2026-12-27T15:59:58Z",
                  "origen": "ESP32"
                }
                """;

        consumidor.consumir(mensaje("simap/maquinas/MOT-001/lecturas", json));

        assertTrue(lecturas.guardadas.isEmpty());
        assertThat(salida.getOut()).contains("Lectura MQTT descartada", "no coincide");
    }

    @Test
    void descartaMensajeFueraDeRangoFisicoOConOrigenDesconocido() {
        String humedadInvalida = """
                {
                  "deviceId": "esp32-mot-001",
                  "codigoMotor": "MOT-001",
                  "temperaturaC": 27.1,
                  "humedadRelativaPct": 150.0,
                  "timestamp": "2026-12-27T15:59:58Z",
                  "origen": "ESP32"
                }
                """;
        String origenInvalido = """
                {
                  "deviceId": "esp32-mot-001",
                  "codigoMotor": "MOT-001",
                  "temperaturaC": 27.1,
                  "humedadRelativaPct": 50.0,
                  "timestamp": "2026-12-27T15:59:58Z",
                  "origen": "DESCONOCIDO"
                }
                """;

        consumidor.consumir(mensaje("simap/maquinas/MOT-001/lecturas", humedadInvalida));
        consumidor.consumir(mensaje("simap/maquinas/MOT-001/lecturas", origenInvalido));

        assertTrue(lecturas.guardadas.isEmpty());
    }

    @Test
    void ignoraReentregaDuplicadaDeQos1() {
        String json = """
                {
                  "deviceId": "esp32-mot-001",
                  "codigoMotor": "MOT-001",
                  "temperaturaC": 27.1,
                  "humedadRelativaPct": 58.0,
                  "timestamp": "2026-12-27T15:59:58Z",
                  "origen": "ESP32"
                }
                """;

        consumidor.consumir(mensaje("simap/maquinas/MOT-001/lecturas", json));
        consumidor.consumir(mensaje("simap/maquinas/MOT-001/lecturas", json));

        assertEquals(1, lecturas.guardadas.size());
    }

    private static Message<String> mensaje(String topico, String payload) {
        return MessageBuilder.withPayload(payload)
                .setHeader(MqttHeaders.RECEIVED_TOPIC, topico)
                .build();
    }

    private static final class MaquinasMemoria implements RepositorioMaquinasLectura {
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

    private static final class DispositivosMemoria implements RepositorioDispositivosIot {
        private final AtomicLong secuencia = new AtomicLong(1);
        private final Map<String, DispositivoIot> porId = new HashMap<>();

        @Override
        public Optional<DispositivoIot> buscarPorIdentificador(String identificadorDispositivo) {
            return Optional.ofNullable(porId.get(identificadorDispositivo));
        }

        @Override
        public DispositivoIot registrarSiNoExiste(long maquinaId, String identificadorDispositivo, Instant conectadoEn) {
            return porId.computeIfAbsent(
                    identificadorDispositivo,
                    id -> new DispositivoIot(secuencia.getAndIncrement(), maquinaId, id, EstadoDispositivoIot.ACTIVO));
        }

        @Override
        public void registrarActividad(long dispositivoId, Instant conectadoEn) {
        }
    }

    private static final class LecturasMemoria implements RepositorioLecturas {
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

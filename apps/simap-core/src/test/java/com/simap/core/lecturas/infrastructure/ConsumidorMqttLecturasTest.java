package com.simap.core.lecturas.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.simap.core.lecturas.application.ProcesarLecturaMqttServicio;
import com.simap.core.lecturas.domain.OrigenLectura;
import org.junit.jupiter.api.Test;
import org.springframework.integration.mqtt.support.MqttHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConsumidorMqttLecturasTest {

    private static final Instant AHORA = Instant.parse("2026-12-22T16:00:00Z");

    private final AlmacenLecturasEnMemoria almacen = new AlmacenLecturasEnMemoria();
    private final ConsumidorMqttLecturas consumidor = new ConsumidorMqttLecturas(
            new ProcesarLecturaMqttServicio(almacen),
            new ObjectMapper(),
            Clock.fixed(AHORA, ZoneOffset.UTC));

    @Test
    void procesaMensajeValidoDeEsp32() {
        String json = """
                {
                  "deviceId": "esp32-mot-001",
                  "codigoMotor": "MOT-001",
                  "temperaturaC": 29.4,
                  "humedadRelativaPct": 63.5,
                  "timestamp": "2026-12-22T15:59:58Z",
                  "origen": "ESP32",
                  "extra": {"rssi": -58}
                }
                """;

        consumidor.consumir(mensaje("simap/maquinas/MOT-001/lecturas", json));

        assertEquals(1, almacen.listarRecientes().size());
        var lectura = almacen.listarRecientes().getFirst();
        assertEquals("esp32-mot-001", lectura.deviceId());
        assertEquals("MOT-001", lectura.codigoMotor());
        assertEquals(new BigDecimal("29.4"), lectura.temperaturaC());
        assertEquals(new BigDecimal("63.5"), lectura.humedadRelativaPct());
        assertEquals(Instant.parse("2026-12-22T15:59:58Z"), lectura.registradoEn());
        assertEquals(AHORA, lectura.recibidoEn());
        assertEquals(OrigenLectura.ESP32, lectura.origen());
        assertEquals(-58, lectura.extra().get("rssi"));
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

        assertEquals(1, almacen.listarRecientes().size());
        assertEquals(AHORA, almacen.listarRecientes().getFirst().registradoEn());
    }

    @Test
    void descartaMensajeConJsonInvalidoSinLanzarExcepcion() {
        consumidor.consumir(mensaje("simap/maquinas/MOT-001/lecturas", "{no-es-json"));

        assertTrue(almacen.listarRecientes().isEmpty());
    }

    @Test
    void descartaMensajeConTopicoNoReconocido() {
        String json = """
                {
                  "deviceId": "esp32-mot-001",
                  "codigoMotor": "MOT-001",
                  "temperaturaC": 27.1,
                  "humedadRelativaPct": 58.0,
                  "timestamp": "2026-12-22T15:59:58Z",
                  "origen": "ESP32"
                }
                """;

        consumidor.consumir(mensaje("otro/topico/MOT-001", json));

        assertTrue(almacen.listarRecientes().isEmpty());
    }

    @Test
    void descartaMensajeSiCodigoMotorNoCoincideConElTopico() {
        String json = """
                {
                  "deviceId": "esp32-mot-001",
                  "codigoMotor": "MOT-002",
                  "temperaturaC": 27.1,
                  "humedadRelativaPct": 58.0,
                  "timestamp": "2026-12-22T15:59:58Z",
                  "origen": "ESP32"
                }
                """;

        consumidor.consumir(mensaje("simap/maquinas/MOT-001/lecturas", json));

        assertTrue(almacen.listarRecientes().isEmpty());
    }

    @Test
    void descartaMensajeFueraDeRangoFisicoOConOrigenDesconocido() {
        String humedadInvalida = """
                {
                  "deviceId": "esp32-mot-001",
                  "codigoMotor": "MOT-001",
                  "temperaturaC": 27.1,
                  "humedadRelativaPct": 150.0,
                  "timestamp": "2026-12-22T15:59:58Z",
                  "origen": "ESP32"
                }
                """;
        String origenInvalido = """
                {
                  "deviceId": "esp32-mot-001",
                  "codigoMotor": "MOT-001",
                  "temperaturaC": 27.1,
                  "humedadRelativaPct": 50.0,
                  "timestamp": "2026-12-22T15:59:58Z",
                  "origen": "DESCONOCIDO"
                }
                """;

        consumidor.consumir(mensaje("simap/maquinas/MOT-001/lecturas", humedadInvalida));
        consumidor.consumir(mensaje("simap/maquinas/MOT-001/lecturas", origenInvalido));

        assertTrue(almacen.listarRecientes().isEmpty());
    }

    @Test
    void ignoraReentregaDuplicadaDeQos1() {
        String json = """
                {
                  "deviceId": "esp32-mot-001",
                  "codigoMotor": "MOT-001",
                  "temperaturaC": 27.1,
                  "humedadRelativaPct": 58.0,
                  "timestamp": "2026-12-22T15:59:58Z",
                  "origen": "ESP32"
                }
                """;

        consumidor.consumir(mensaje("simap/maquinas/MOT-001/lecturas", json));
        consumidor.consumir(mensaje("simap/maquinas/MOT-001/lecturas", json));

        assertEquals(1, almacen.listarRecientes().size());
    }

    private static Message<String> mensaje(String topico, String payload) {
        return MessageBuilder.withPayload(payload)
                .setHeader(MqttHeaders.RECEIVED_TOPIC, topico)
                .build();
    }
}

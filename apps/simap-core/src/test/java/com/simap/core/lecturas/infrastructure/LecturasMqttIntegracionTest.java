package com.simap.core.lecturas.infrastructure;

import com.simap.core.SoportePostgresTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.integration.mqtt.support.MqttHeaders;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@DirtiesContext
class LecturasMqttIntegracionTest extends SoportePostgresTest {

    @Autowired
    @Qualifier(MqttLecturasConfiguracion.CANAL_LECTURAS_ENTRADA)
    private MessageChannel canalEntrada;

    @Autowired
    private MockMvc mvc;

    @Test
    void recibeLecturaEnElCanalSpringIntegrationYLaExponeEnDesarrollo() throws Exception {
        String payload = """
                {
                  "deviceId": "esp32-mot-001",
                  "codigoMotor": "MOT-001",
                  "temperaturaC": 31.2,
                  "humedadRelativaPct": 64.8,
                  "timestamp": "2026-12-22T16:15:00Z",
                  "origen": "ESP32",
                  "extra": {"sensor": "DHT22"}
                }
                """;

        canalEntrada.send(MessageBuilder.withPayload(payload)
                .setHeader(MqttHeaders.RECEIVED_TOPIC, "simap/maquinas/MOT-001/lecturas")
                .build());

        mvc.perform(get("/api/v1/lecturas/recientes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].deviceId").value("esp32-mot-001"))
                .andExpect(jsonPath("$[0].codigoMotor").value("MOT-001"))
                .andExpect(jsonPath("$[0].temperaturaC").value(31.2))
                .andExpect(jsonPath("$[0].humedadRelativaPct").value(64.8))
                .andExpect(jsonPath("$[0].origen").value("ESP32"))
                .andExpect(jsonPath("$[0].extra.sensor").value("DHT22"));
    }
}

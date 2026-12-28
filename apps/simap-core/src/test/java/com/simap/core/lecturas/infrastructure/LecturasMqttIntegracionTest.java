package com.simap.core.lecturas.infrastructure;

import com.simap.core.SoportePostgresTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.integration.mqtt.support.MqttHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@ExtendWith(OutputCaptureExtension.class)
class LecturasMqttIntegracionTest extends SoportePostgresTest {

    @Autowired
    @Qualifier(MqttLecturasConfiguracion.CANAL_LECTURAS_ENTRADA)
    private MessageChannel canalEntrada;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MockMvc mvc;

    private long areaId;
    private long tipoMotorId;
    private long maquinaMot001Id;

    @BeforeEach
    void prepararBaseDeDatos() {
        jdbc.update("DELETE FROM lectura_sensor");
        jdbc.update("DELETE FROM dispositivo_iot");
        jdbc.update("DELETE FROM maquina");
        jdbc.update("DELETE FROM area");

        tipoMotorId = jdbc.queryForObject(
                "SELECT id FROM tipo_maquina WHERE codigo = 'MOTOR_ELECTRICO'",
                Long.class);
        areaId = jdbc.queryForObject("""
                INSERT INTO area (codigo, nombre)
                VALUES ('PLANTA-1', 'Planta Principal')
                RETURNING id
                """, Long.class);
        maquinaMot001Id = crearMaquina("MOT-001", "Motor bomba principal");
    }

    @Test
    void guardaLecturaMqttEnPostgresConIdempotenciaYLaExponeEnDesarrollo() throws Exception {
        String payload = """
                {
                  "deviceId": "esp32-mot-001",
                  "codigoMotor": "MOT-001",
                  "temperaturaC": 31.25,
                  "humedadRelativaPct": 64.80,
                  "timestamp": "2026-12-27T16:15:00Z",
                  "origen": "ESP32",
                  "extra": {"sensor": "DHT22", "rssi": -61}
                }
                """;

        enviarMqtt("simap/maquinas/MOT-001/lecturas", payload);
        // Reentrega duplicada de QoS 1 debe ignorarse por UNIQUE(dispositivo_iot_id, registrado_en)
        enviarMqtt("simap/maquinas/MOT-001/lecturas", payload);

        Integer totalLecturas = jdbc.queryForObject("SELECT COUNT(*) FROM lectura_sensor", Integer.class);
        assertThat(totalLecturas).isEqualTo(1);

        Map<String, Object> fila = jdbc.queryForMap("""
                SELECT l.maquina_id,
                       l.temperatura_c,
                       l.humedad_relativa_pct,
                       l.origen,
                       l.fuera_de_rango,
                       l.extra::text AS extra_json,
                       d.identificador_dispositivo,
                       d.ultima_conexion_en
                FROM lectura_sensor l
                JOIN dispositivo_iot d ON d.id = l.dispositivo_iot_id
                """);
        assertThat(((Number) fila.get("maquina_id")).longValue()).isEqualTo(maquinaMot001Id);
        assertThat((BigDecimal) fila.get("temperatura_c")).isEqualByComparingTo("31.25");
        assertThat((BigDecimal) fila.get("humedad_relativa_pct")).isEqualByComparingTo("64.80");
        assertThat(fila.get("origen")).isEqualTo("ESP32");
        assertThat(fila.get("fuera_de_rango")).isEqualTo(false);
        assertThat(fila.get("identificador_dispositivo")).isEqualTo("esp32-mot-001");
        assertThat(fila.get("ultima_conexion_en")).isNotNull();
        assertThat((String) fila.get("extra_json")).contains("DHT22");

        mvc.perform(get("/api/v1/lecturas/recientes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].deviceId").value("esp32-mot-001"))
                .andExpect(jsonPath("$[0].codigoMotor").value("MOT-001"))
                .andExpect(jsonPath("$[0].temperaturaC").value(31.25))
                .andExpect(jsonPath("$[0].humedadRelativaPct").value(64.80))
                .andExpect(jsonPath("$[0].origen").value("ESP32"))
                .andExpect(jsonPath("$[0].fueraDeRango").value(false))
                .andExpect(jsonPath("$[0].extra.sensor").value("DHT22"));
    }

    @Test
    void descartaYRegistraEnLogMaquinaDesconocidaYMensajesInvalidos(CapturedOutput salida) {
        String maquinaDesconocida = """
                {
                  "deviceId": "esp32-mot-999",
                  "codigoMotor": "MOT-999",
                  "temperaturaC": 40.0,
                  "humedadRelativaPct": 50.0,
                  "timestamp": "2026-12-27T16:20:00Z",
                  "origen": "ESP32"
                }
                """;
        String humedadInvalida = """
                {
                  "deviceId": "esp32-mot-001",
                  "codigoMotor": "MOT-001",
                  "temperaturaC": 40.0,
                  "humedadRelativaPct": 140.0,
                  "timestamp": "2026-12-27T16:21:00Z",
                  "origen": "ESP32"
                }
                """;

        enviarMqtt("simap/maquinas/MOT-999/lecturas", maquinaDesconocida);
        enviarMqtt("simap/maquinas/MOT-001/lecturas", humedadInvalida);
        enviarMqtt("simap/maquinas/MOT-001/lecturas", "{json-roto");

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM lectura_sensor", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM dispositivo_iot", Integer.class)).isZero();
        assertThat(salida.getOut())
                .contains("MOT-999")
                .contains("humedad relativa")
                .contains("JSON inválido");
    }

    @Test
    void descartaLecturaDeDispositivoDeOtraMaquinaODispositivoInactivo(CapturedOutput salida) {
        long maquinaMot002Id = crearMaquina("MOT-002", "Motor compresor 2");
        jdbc.update("""
                INSERT INTO dispositivo_iot (maquina_id, identificador_dispositivo, nombre, estado)
                VALUES (?, 'esp32-mot-002', 'ESP32 Motor 2', 'ACTIVO'),
                       (?, 'esp32-inactivo', 'ESP32 Inactivo', 'INACTIVO')
                """, maquinaMot002Id, maquinaMot001Id);

        String dispositivoAjeno = """
                {
                  "deviceId": "esp32-mot-002",
                  "codigoMotor": "MOT-001",
                  "temperaturaC": 42.0,
                  "humedadRelativaPct": 55.0,
                  "timestamp": "2026-12-27T16:25:00Z",
                  "origen": "ESP32"
                }
                """;
        String dispositivoInactivo = """
                {
                  "deviceId": "esp32-inactivo",
                  "codigoMotor": "MOT-001",
                  "temperaturaC": 42.0,
                  "humedadRelativaPct": 55.0,
                  "timestamp": "2026-12-27T16:26:00Z",
                  "origen": "ESP32"
                }
                """;

        enviarMqtt("simap/maquinas/MOT-001/lecturas", dispositivoAjeno);
        enviarMqtt("simap/maquinas/MOT-001/lecturas", dispositivoInactivo);

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM lectura_sensor", Integer.class)).isZero();
        assertThat(salida.getOut())
                .contains("esp32-mot-002")
                .contains("esp32-inactivo");
    }

    @Test
    void configuraUmbralesDelMotorYMarcaLecturasFueraDeRangoEnPostgres() throws Exception {
        String cuerpoUmbrales = """
                {
                  "temperaturaAlertaC": 70.00,
                  "temperaturaCriticaC": 85.00,
                  "humedadMaximaPct": 75.00
                }
                """;

        mvc.perform(put("/api/v1/maquinas/MOT-001/umbrales")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpoUmbrales))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigoInterno").value("MOT-001"))
                .andExpect(jsonPath("$.temperaturaAlertaC").value(70.00))
                .andExpect(jsonPath("$.temperaturaCriticaC").value(85.00))
                .andExpect(jsonPath("$.humedadMaximaPct").value(75.00));

        mvc.perform(get("/api/v1/maquinas/MOT-001/umbrales"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.temperaturaAlertaC").value(70.00))
                .andExpect(jsonPath("$.temperaturaCriticaC").value(85.00))
                .andExpect(jsonPath("$.humedadMaximaPct").value(75.00));

        enviarMqtt("simap/maquinas/MOT-001/lecturas", """
                {
                  "deviceId": "simulador-mot-001",
                  "codigoMotor": "MOT-001",
                  "temperaturaC": 68.50,
                  "humedadRelativaPct": 70.00,
                  "timestamp": "2026-12-27T16:30:00Z",
                  "origen": "SIMULADOR"
                }
                """);
        enviarMqtt("simap/maquinas/MOT-001/lecturas", """
                {
                  "deviceId": "simulador-mot-001",
                  "codigoMotor": "MOT-001",
                  "temperaturaC": 74.20,
                  "humedadRelativaPct": 55.00,
                  "timestamp": "2026-12-27T16:31:00Z",
                  "origen": "SIMULADOR"
                }
                """);
        enviarMqtt("simap/maquinas/MOT-001/lecturas", """
                {
                  "deviceId": "simulador-mot-001",
                  "codigoMotor": "MOT-001",
                  "temperaturaC": 55.00,
                  "humedadRelativaPct": 82.00,
                  "timestamp": "2026-12-27T16:32:00Z",
                  "origen": "SIMULADOR"
                }
                """);

        var resultados = jdbc.queryForList("""
                SELECT temperatura_c, humedad_relativa_pct, fuera_de_rango
                FROM lectura_sensor
                ORDER BY registrado_en ASC
                """);
        assertThat(resultados).hasSize(3);
        assertThat(resultados.get(0).get("fuera_de_rango")).isEqualTo(false);
        assertThat(resultados.get(1).get("fuera_de_rango")).isEqualTo(true);
        assertThat(resultados.get(2).get("fuera_de_rango")).isEqualTo(true);

        mvc.perform(get("/api/v1/lecturas/recientes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].fueraDeRango").value(true))
                .andExpect(jsonPath("$[1].fueraDeRango").value(true))
                .andExpect(jsonPath("$[2].fueraDeRango").value(false));
    }

    @Test
    void validaErroresDeUmbralesYMaquinaInexistenteEnApiRest() throws Exception {
        mvc.perform(put("/api/v1/maquinas/MOT-001/umbrales")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "temperaturaAlertaC": 85.00,
                                  "temperaturaCriticaC": 80.00,
                                  "humedadMaximaPct": 75.00
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").exists());

        mvc.perform(put("/api/v1/maquinas/MOT-001/umbrales")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "temperaturaAlertaC": 70.00,
                                  "temperaturaCriticaC": 85.00,
                                  "humedadMaximaPct": 110.00
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").exists());

        mvc.perform(get("/api/v1/maquinas/MOT-404/umbrales"))
                .andExpect(status().isNotFound());

        mvc.perform(put("/api/v1/maquinas/MOT-404/umbrales")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "temperaturaAlertaC": 70.00,
                                  "temperaturaCriticaC": 85.00,
                                  "humedadMaximaPct": 80.00
                                }
                                """))
                .andExpect(status().isNotFound());
    }

    private long crearMaquina(String codigoInterno, String nombre) {
        return jdbc.queryForObject("""
                INSERT INTO maquina (area_id, tipo_maquina_id, codigo_interno, nombre)
                VALUES (?, ?, ?, ?)
                RETURNING id
                """, Long.class, areaId, tipoMotorId, codigoInterno, nombre);
    }

    private void enviarMqtt(String topico, String payload) {
        canalEntrada.send(MessageBuilder.withPayload(payload)
                .setHeader(MqttHeaders.RECEIVED_TOPIC, topico)
                .build());
    }
}

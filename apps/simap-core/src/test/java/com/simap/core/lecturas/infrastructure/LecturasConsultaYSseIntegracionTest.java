package com.simap.core.lecturas.infrastructure;

import com.simap.core.SoportePostgresTest;
import com.simap.core.lecturas.application.ProcesarLecturaMqtt;
import com.simap.core.lecturas.application.ProcesarLecturaMqttServicio;
import com.simap.core.lecturas.application.PublicadorLecturasEnVivo;
import com.simap.core.lecturas.application.RepositorioDispositivosIot;
import com.simap.core.lecturas.application.RepositorioLecturas;
import com.simap.core.lecturas.application.RepositorioMaquinasLectura;
import com.simap.core.lecturas.domain.LecturaSensor;
import com.simap.core.lecturas.domain.OrigenLectura;
import com.simap.core.usuarios.application.EmisorTokenAcceso;
import jakarta.servlet.DispatcherType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.integration.mqtt.support.MqttHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class LecturasConsultaYSseIntegracionTest extends SoportePostgresTest {

    private static final Instant AHORA = Instant.parse("2026-12-27T18:00:00Z");
    private static final String STREAM = "/api/v1/maquinas/MOT-001/lecturas/stream";

    @Autowired
    @Qualifier(MqttLecturasConfiguracion.CANAL_LECTURAS_ENTRADA)
    private MessageChannel canalEntrada;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private BrokerLecturasSse brokerSse;

    @Autowired
    private PublicadorLecturasEnVivo publicadorLecturas;

    @Autowired
    private RepositorioMaquinasLectura repositorioMaquinas;

    @Autowired
    private RepositorioDispositivosIot repositorioDispositivos;

    @Autowired
    private RepositorioLecturas repositorioLecturas;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EmisorTokenAcceso emisorToken;

    @MockitoBean(name = "relojAplicacion")
    private Clock relojAplicacion;

    private final AtomicReference<Instant> ahora = new AtomicReference<>(AHORA);

    private long areaId;
    private long tipoMotorId;

    @BeforeEach
    void prepararBaseDeDatos() {
        ahora.set(AHORA);
        when(relojAplicacion.instant()).thenAnswer(invocacion -> ahora.get());
        brokerSse.completarSuscriptoresDe("MOT-001");
        brokerSse.completarSuscriptoresDe("MOT-002");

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
        crearMaquina("MOT-001", "Motor bomba principal", "ACTIVA");
        crearMaquina("MOT-002", "Motor compresor auxiliar", "ACTIVA");
    }

    @Test
    void rechazaLaAperturaSiElJwtVenceDespuesDeAutenticarse() throws Exception {
        var token = emisorToken.emitir(1, Set.of("MAQUINA_VER"));
        when(relojAplicacion.instant()).thenReturn(AHORA, token.expiraEn());

        mvc.perform(get(STREAM).header(HttpHeaders.AUTHORIZATION, "Bearer " + token.valor())
                        .param("expiraEn", token.expiraEn().plusSeconds(1000).toString()))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, containsString("error=\"invalid_token\"")))
                .andExpect(request().asyncNotStarted());

        assertThat(brokerSse.suscriptoresActivos("MOT-001")).isZero();
    }

    @Test
    void conservaLaAutenticacionEnRedispatchYCierraElStreamSinAceptarUnaReconexionVencida() throws Exception {
        var token = emisorToken.emitir(1, Set.of("MAQUINA_VER"));
        String bearer = "Bearer " + token.valor();
        MvcResult flujo = mvc.perform(get(STREAM).header(HttpHeaders.AUTHORIZATION, bearer)
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted())
                .andReturn();
        assertThat(brokerSse.suscriptoresActivos("MOT-001")).isEqualTo(1);

        ahora.set(token.expiraEn());
        brokerSse.enviarHeartbeat();
        assertThat(brokerSse.suscriptoresActivos("MOT-001")).isZero();

        flujo.getRequest().removeHeader(HttpHeaders.AUTHORIZATION);
        mvc.perform(asyncDispatch(flujo))
                .andExpect(resultado -> assertThat(resultado.getRequest().getDispatcherType())
                        .isEqualTo(DispatcherType.ASYNC))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
                .andExpect(content().string(containsString("event:conectado")));

        mvc.perform(get(STREAM).header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, containsString("error=\"invalid_token\"")))
                .andExpect(request().asyncNotStarted());
        assertThat(brokerSse.suscriptoresActivos("MOT-001")).isZero();
    }

    @AfterEach
    void limpiarSuscriptores() {
        brokerSse.completarSuscriptoresDe("MOT-001");
        brokerSse.completarSuscriptoresDe("MOT-002");
    }

    @Test
    void consultaHistoricoPaginadoPorRangoDeFechasYOrdenEnPostgres() throws Exception {
        enviarLectura("MOT-001", "esp32-mot-001", "30.10", "50.00", "2026-12-27T10:00:00Z");
        enviarLectura("MOT-001", "esp32-mot-001", "35.20", "52.00", "2026-12-27T11:00:00Z");
        enviarLectura("MOT-001", "esp32-mot-001", "40.30", "54.00", "2026-12-27T12:00:00Z");
        enviarLectura("MOT-001", "esp32-mot-001", "45.40", "56.00", "2026-12-27T13:00:00Z");
        enviarLectura("MOT-002", "esp32-mot-002", "99.90", "88.00", "2026-12-27T11:30:00Z");

        // Consulta por defecto: DESC, solo MOT-001
        mvc.perform(get("/api/v1/maquinas/MOT-001/lecturas").with(tokenConPermisos("MAQUINA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigoInterno").value("MOT-001"))
                .andExpect(jsonPath("$.orden").value("DESC"))
                .andExpect(jsonPath("$.pagina").value(0))
                .andExpect(jsonPath("$.tamano").value(50))
                .andExpect(jsonPath("$.totalElementos").value(4))
                .andExpect(jsonPath("$.totalPaginas").value(1))
                .andExpect(jsonPath("$.tieneSiguiente").value(false))
                .andExpect(jsonPath("$.tieneAnterior").value(false))
                .andExpect(jsonPath("$.elementos.length()").value(4))
                .andExpect(jsonPath("$.elementos[0].temperaturaC").value(45.4))
                .andExpect(jsonPath("$.elementos[3].temperaturaC").value(30.1));

        // Rango con zona horaria (-05:00 equivalente a 11:00Z..13:00Z), ASC, página 0 de tamaño 2
        mvc.perform(get("/api/v1/maquinas/MOT-001/lecturas").with(tokenConPermisos("MAQUINA_VER"))
                        .param("desde", "2026-12-27T06:00:00-05:00")
                        .param("hasta", "2026-12-27T13:00:00Z")
                        .param("pagina", "0")
                        .param("tamano", "2")
                        .param("orden", "ASC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orden").value("ASC"))
                .andExpect(jsonPath("$.totalElementos").value(3))
                .andExpect(jsonPath("$.totalPaginas").value(2))
                .andExpect(jsonPath("$.tieneSiguiente").value(true))
                .andExpect(jsonPath("$.tieneAnterior").value(false))
                .andExpect(jsonPath("$.elementos.length()").value(2))
                .andExpect(jsonPath("$.elementos[0].registradoEn").value("2026-12-27T11:00:00Z"))
                .andExpect(jsonPath("$.elementos[1].registradoEn").value("2026-12-27T12:00:00Z"));

        // Segunda página del mismo rango
        mvc.perform(get("/api/v1/maquinas/MOT-001/lecturas").with(tokenConPermisos("MAQUINA_VER"))
                        .param("desde", "2026-12-27T11:00:00Z")
                        .param("hasta", "2026-12-27T13:00:00Z")
                        .param("pagina", "1")
                        .param("tamano", "2")
                        .param("orden", "asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tieneSiguiente").value(false))
                .andExpect(jsonPath("$.tieneAnterior").value(true))
                .andExpect(jsonPath("$.elementos.length()").value(1))
                .andExpect(jsonPath("$.elementos[0].registradoEn").value("2026-12-27T13:00:00Z"));

        // Página fuera de rango mantiene metadatos y devuelve lista vacía
        mvc.perform(get("/api/v1/maquinas/MOT-001/lecturas").with(tokenConPermisos("MAQUINA_VER"))
                        .param("pagina", "5")
                        .param("tamano", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(4))
                .andExpect(jsonPath("$.totalPaginas").value(2))
                .andExpect(jsonPath("$.tieneSiguiente").value(false))
                .andExpect(jsonPath("$.tieneAnterior").value(true))
                .andExpect(jsonPath("$.elementos.length()").value(0));
    }

    @Test
    void consultaLecturaActualConYSinLecturasYConUmbrales() throws Exception {
        mvc.perform(put("/api/v1/maquinas/MOT-001/umbrales").with(tokenConPermisos("MAQUINA_GESTIONAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "temperaturaAlertaC": 70.00,
                                  "temperaturaCriticaC": 85.00,
                                  "humedadMaximaPct": 75.00
                                }
                                """))
                .andExpect(status().isOk());

        // Sin lecturas todavía
        mvc.perform(get("/api/v1/maquinas/MOT-001/lecturas/actual").with(tokenConPermisos("MAQUINA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigoInterno").value("MOT-001"))
                .andExpect(jsonPath("$.estadoMaquina").value("ACTIVA"))
                .andExpect(jsonPath("$.umbrales.temperaturaAlertaC").value(70.0))
                .andExpect(jsonPath("$.umbrales.temperaturaCriticaC").value(85.0))
                .andExpect(jsonPath("$.umbrales.humedadMaximaPct").value(75.0))
                .andExpect(jsonPath("$.lectura").doesNotExist());

        // Llegan lecturas fuera de orden: actual debe devolver la de registradoEn más reciente
        enviarLectura("MOT-001", "esp32-mot-001", "74.50", "60.00", "2026-12-27T14:05:00Z");
        enviarLectura("MOT-001", "esp32-mot-001", "50.00", "55.00", "2026-12-27T14:00:00Z");

        mvc.perform(get("/api/v1/maquinas/MOT-001/lecturas/actual").with(tokenConPermisos("MAQUINA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigoInterno").value("MOT-001"))
                .andExpect(jsonPath("$.lectura.temperaturaC").value(74.5))
                .andExpect(jsonPath("$.lectura.fueraDeRango").value(true))
                .andExpect(jsonPath("$.lectura.registradoEn").value("2026-12-27T14:05:00Z"));
    }

    @Test
    void validaErrores400Y404EnHistoricoActualYStream() throws Exception {
        // Motor inexistente -> 404
        mvc.perform(get("/api/v1/maquinas/MOT-404/lecturas").with(tokenConPermisos("MAQUINA_VER")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/maquinas/MOT-404/lecturas/actual").with(tokenConPermisos("MAQUINA_VER")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/maquinas/MOT-404/lecturas/stream").with(tokenConPermisos("MAQUINA_VER"))
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isNotFound());

        // Código en blanco -> 400
        mvc.perform(get("/api/v1/maquinas/{codigo}/lecturas", " ").with(tokenConPermisos("MAQUINA_VER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").exists());
        mvc.perform(get("/api/v1/maquinas/{codigo}/lecturas/actual", " ").with(tokenConPermisos("MAQUINA_VER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").exists());
        mvc.perform(get("/api/v1/maquinas/{codigo}/lecturas/stream", " ").with(tokenConPermisos("MAQUINA_VER"))
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.mensaje").exists());

        // Fechas, rango, paginación y orden inválidos -> 400
        mvc.perform(get("/api/v1/maquinas/MOT-001/lecturas").with(tokenConPermisos("MAQUINA_VER"))
                        .param("desde", "2026-12-27T15:00:00Z")
                        .param("hasta", "2026-12-27T14:00:00Z"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").exists());

        mvc.perform(get("/api/v1/maquinas/MOT-001/lecturas").with(tokenConPermisos("MAQUINA_VER"))
                        .param("desde", "no-es-fecha"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").exists());

        mvc.perform(get("/api/v1/maquinas/MOT-001/lecturas").with(tokenConPermisos("MAQUINA_VER"))
                        .param("pagina", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").exists());

        mvc.perform(get("/api/v1/maquinas/MOT-001/lecturas").with(tokenConPermisos("MAQUINA_VER"))
                        .param("pagina", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").exists());

        mvc.perform(get("/api/v1/maquinas/MOT-001/lecturas").with(tokenConPermisos("MAQUINA_VER"))
                        .param("tamano", "201"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").exists());

        mvc.perform(get("/api/v1/maquinas/MOT-001/lecturas").with(tokenConPermisos("MAQUINA_VER"))
                        .param("orden", "ALEATORIO"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").exists());
    }

    @Test
    void recibeLecturasEnTiempoRealPorSseAlIngresarMensajesMqttYSoloDelMotorSuscrito() throws Exception {
        mvc.perform(put("/api/v1/maquinas/MOT-001/umbrales").with(tokenConPermisos("MAQUINA_GESTIONAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"temperaturaAlertaC": 70.00}
                                """))
                .andExpect(status().isOk());

        MvcResult flujo = mvc.perform(get("/api/v1/maquinas/MOT-001/lecturas/stream").with(tokenConPermisos("MAQUINA_VER"))
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(request().asyncStarted())
                .andReturn();

        assertThat(brokerSse.suscriptoresActivos("MOT-001")).isEqualTo(1);

        // Lectura de otro motor no debe llegar al stream de MOT-001
        enviarLectura("MOT-002", "esp32-mot-002", "44.00", "50.00", "2026-12-27T18:00:00Z");

        // Lectura nueva de MOT-001 (fuera de rango) + reentrega duplicada QoS 1
        enviarLectura("MOT-001", "esp32-mot-001", "73.40", "61.20", "2026-12-27T18:01:00Z");
        enviarLectura("MOT-001", "esp32-mot-001", "73.40", "61.20", "2026-12-27T18:01:00Z");

        brokerSse.vaciarColaDifusion();
        brokerSse.completarSuscriptoresDe("MOT-001");

        MvcResult completado = mvc.perform(asyncDispatch(flujo))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
                .andExpect(header().string("Cache-Control", "no-cache"))
                .andExpect(header().string("X-Accel-Buffering", "no"))
                .andReturn();

        String cuerpoSse = completado.getResponse().getContentAsString();
        assertThat(cuerpoSse)
                .contains("event:conectado")
                .contains("\"codigoInterno\":\"MOT-001\"")
                .contains("event:lectura")
                .contains("\"temperaturaC\":73.40")
                .contains("\"fueraDeRango\":true")
                .doesNotContain("MOT-002");
        // Solo un evento 'lectura' pese a la reentrega duplicada de QoS 1
        assertThat(cuerpoSse.split("event:lectura", -1)).hasSize(2);
        assertThat(brokerSse.suscriptoresActivos("MOT-001")).isZero();
    }

    @Test
    void noEmiteEventoSseCuandoLaTransaccionHaceRollback() throws Exception {
        MvcResult flujo = mvc.perform(get("/api/v1/maquinas/MOT-001/lecturas/stream").with(tokenConPermisos("MAQUINA_VER"))
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(request().asyncStarted())
                .andReturn();

        var servicio = new ProcesarLecturaMqttServicio(
                repositorioMaquinas,
                repositorioDispositivos,
                repositorioLecturas,
                publicadorLecturas);
        var lectura = new LecturaSensor(
                "esp32-rollback-001",
                "MOT-001",
                new BigDecimal("62.00"),
                new BigDecimal("58.00"),
                Instant.parse("2026-12-27T19:00:00Z"),
                Instant.parse("2026-12-27T19:00:01Z"),
                OrigenLectura.ESP32,
                Map.of());

        ProcesarLecturaMqtt.Resultado resultado = transactionTemplate.execute(status -> {
            var res = servicio.procesar("MOT-001", lectura);
            // Fuerza rollback después de que publicadorLecturas registró la sincronización afterCommit
            status.setRollbackOnly();
            return res;
        });

        assertThat(resultado).isNotNull();
        assertThat(resultado.estado()).isEqualTo(ProcesarLecturaMqtt.Estado.ACEPTADA);

        brokerSse.vaciarColaDifusion();
        brokerSse.completarSuscriptoresDe("MOT-001");
        MvcResult completado = mvc.perform(asyncDispatch(flujo))
                .andExpect(status().isOk())
                .andReturn();

        String cuerpoSse = completado.getResponse().getContentAsString();
        assertThat(cuerpoSse)
                .contains("event:conectado")
                .doesNotContain("event:lectura")
                .doesNotContain("esp32-rollback-001");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM lectura_sensor", Integer.class)).isZero();
    }

    @Test
    void documentaLecturasYLosErroresDeSeguridadEnOpenApi() throws Exception {
        var contrato = mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/maquinas/{codigoInterno}/lecturas'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/maquinas/{codigoInterno}/lecturas/actual'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/maquinas/{codigoInterno}/lecturas/stream'].get").exists());
        String motor = "$.paths['/api/v1/maquinas/{codigoInterno}";
        for (String operacion : List.of("/lecturas'].get", "/lecturas/actual'].get",
                "/umbrales'].get", "/umbrales'].put")) {
            contrato.andExpect(jsonPath(motor + operacion + ".responses['401']").exists())
                    .andExpect(jsonPath(motor + operacion + ".responses['403']").exists());
        }
    }

    private void crearMaquina(String codigoInterno, String nombre, String estado) {
        jdbc.update("""
                INSERT INTO maquina (area_id, tipo_maquina_id, codigo_interno, nombre, estado)
                VALUES (?, ?, ?, ?, ?)
                """, areaId, tipoMotorId, codigoInterno, nombre, estado);
    }

    private void enviarLectura(
            String codigoMotor,
            String deviceId,
            String temperaturaC,
            String humedadPct,
            String timestamp) {
        String payload = """
                {
                  "deviceId": "%s",
                  "codigoMotor": "%s",
                  "temperaturaC": %s,
                  "humedadRelativaPct": %s,
                  "timestamp": "%s",
                  "origen": "ESP32"
                }
                """.formatted(deviceId, codigoMotor, temperaturaC, humedadPct, timestamp);
        canalEntrada.send(MessageBuilder.withPayload(payload)
                .setHeader(MqttHeaders.RECEIVED_TOPIC, "simap/maquinas/" + codigoMotor + "/lecturas")
                .build());
    }
}

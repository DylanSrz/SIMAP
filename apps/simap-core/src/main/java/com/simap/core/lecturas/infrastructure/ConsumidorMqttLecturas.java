package com.simap.core.lecturas.infrastructure;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.simap.core.lecturas.application.ProcesarLecturaMqtt;
import com.simap.core.lecturas.domain.LecturaSensor;
import com.simap.core.lecturas.domain.OrigenLectura;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.integration.mqtt.support.MqttHeaders;
import org.springframework.messaging.Message;

import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

class ConsumidorMqttLecturas {

    private static final Logger LOG = LoggerFactory.getLogger(ConsumidorMqttLecturas.class);
    private static final Pattern PATRON_TOPICO_LECTURAS = Pattern.compile("^simap/maquinas/([^/]+)/lecturas$");

    private final ProcesarLecturaMqtt procesarLectura;
    private final ObjectMapper objectMapper;
    private final Clock reloj;

    ConsumidorMqttLecturas(ProcesarLecturaMqtt procesarLectura, ObjectMapper objectMapper, Clock reloj) {
        this.procesarLectura = procesarLectura;
        this.objectMapper = objectMapper;
        this.reloj = reloj;
    }

    void consumir(Message<?> mensaje) {
        String topico = mensaje.getHeaders().get(MqttHeaders.RECEIVED_TOPIC, String.class);
        Optional<String> codigoEnTopico = extraerCodigoMotor(topico);
        if (codigoEnTopico.isEmpty()) {
            LOG.warn("Mensaje MQTT descartado: tópico no reconocido [{}]", topico);
            return;
        }

        String crudo = String.valueOf(mensaje.getPayload());
        PayloadLecturaMqtt payload;
        try {
            payload = objectMapper.readValue(crudo, PayloadLecturaMqtt.class);
        } catch (JsonProcessingException ex) {
            LOG.warn("Mensaje MQTT descartado en [{}]: JSON inválido ({})", topico, ex.getOriginalMessage());
            return;
        }

        Instant recibidoEn = Instant.now(reloj);
        LecturaSensor lectura;
        try {
            lectura = construirLectura(payload, recibidoEn);
        } catch (IllegalArgumentException | DateTimeParseException ex) {
            LOG.warn("Mensaje MQTT descartado en [{}]: {}", topico, ex.getMessage());
            return;
        }

        var resultado = procesarLectura.procesar(codigoEnTopico.get(), lectura);
        switch (resultado.estado()) {
            case ACEPTADA -> LOG.info(
                    "Lectura MQTT recibida [topico={}, deviceId={}, codigoMotor={}, tempC={}, humPct={}, origen={}, registradoEn={}]",
                    topico,
                    lectura.deviceId(),
                    lectura.codigoMotor(),
                    lectura.temperaturaC(),
                    lectura.humedadRelativaPct(),
                    lectura.origen(),
                    lectura.registradoEn());
            case DUPLICADA -> LOG.info("Lectura MQTT duplicada ignorada en [{}]: {}", topico, resultado.detalle());
            case RECHAZADA_TOPICO_INCONSISTENTE -> LOG.warn("Lectura MQTT rechazada en [{}]: {}", topico, resultado.detalle());
        }
    }

    static Optional<String> extraerCodigoMotor(String topico) {
        if (topico == null || topico.isBlank()) {
            return Optional.empty();
        }
        var matcher = PATRON_TOPICO_LECTURAS.matcher(topico);
        return matcher.matches() ? Optional.of(matcher.group(1)) : Optional.empty();
    }

    private static LecturaSensor construirLectura(PayloadLecturaMqtt payload, Instant recibidoEn) {
        if (payload == null) {
            throw new IllegalArgumentException("El payload de lectura está vacío");
        }
        Instant registradoEn = (payload.timestamp() == null || payload.timestamp().isBlank())
                ? recibidoEn
                : Instant.parse(payload.timestamp());
        OrigenLectura origen = parsearOrigen(payload.origen());

        return new LecturaSensor(
                payload.deviceId(),
                payload.codigoMotor(),
                payload.temperaturaC(),
                payload.humedadRelativaPct(),
                registradoEn,
                recibidoEn,
                origen,
                payload.extra());
    }

    private static OrigenLectura parsearOrigen(String origen) {
        if (origen == null || origen.isBlank()) {
            throw new IllegalArgumentException("Se requiere el origen de la lectura (ESP32 o SIMULADOR)");
        }
        try {
            return OrigenLectura.valueOf(origen.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Origen de lectura no válido: " + origen, ex);
        }
    }
}

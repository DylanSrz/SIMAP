package com.simap.core.lecturas.infrastructure;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.simap.core.lecturas.application.ProcesarLecturaMqtt;
import com.simap.core.lecturas.domain.LecturaSensor;
import com.simap.core.lecturas.domain.OrigenLectura;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.integration.mqtt.support.MqttHeaders;
import org.springframework.messaging.Message;
import org.springframework.transaction.TransactionException;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

class ConsumidorMqttLecturas {

    static final String TOPICO_POR_DEFECTO = "simap/maquinas/+/lecturas";

    private static final Logger LOG = LoggerFactory.getLogger(ConsumidorMqttLecturas.class);

    private final ProcesarLecturaMqtt procesarLectura;
    private final ObjectMapper objectMapper;
    private final Clock reloj;
    private final Pattern patronTopico;

    ConsumidorMqttLecturas(
            ProcesarLecturaMqtt procesarLectura,
            ObjectMapper objectMapper,
            Clock reloj,
            String topicoConfigurado) {
        this.procesarLectura = procesarLectura;
        this.objectMapper = objectMapper;
        this.reloj = reloj;
        this.patronTopico = compilarPatronTopico(topicoConfigurado);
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

        ProcesarLecturaMqtt.Resultado resultado;
        try {
            resultado = procesarLectura.procesar(codigoEnTopico.get(), lectura);
        } catch (DataAccessResourceFailureException | TransientDataAccessException | TransactionException ex) {
            LOG.error(
                    "Error temporal de base de datos al procesar lectura MQTT [topico={}, deviceId={}, codigoMotor={}, registradoEn={}]; se propaga para evitar confirmación silenciosa",
                    topico,
                    lectura.deviceId(),
                    lectura.codigoMotor(),
                    lectura.registradoEn(),
                    ex);
            throw ex;
        } catch (DataIntegrityViolationException ex) {
            LOG.error(
                    "Lectura MQTT descartada por violación de integridad [topico={}, deviceId={}, codigoMotor={}, registradoEn={}]: {}",
                    topico,
                    lectura.deviceId(),
                    lectura.codigoMotor(),
                    lectura.registradoEn(),
                    ex.getMostSpecificCause().getMessage());
            return;
        }

        switch (resultado.estado()) {
            case ACEPTADA -> {
                if (resultado.fueraDeRango()) {
                    LOG.warn(
                            "Lectura MQTT fuera de rango guardada [topico={}, deviceId={}, codigoMotor={}, tempC={}, humPct={}, origen={}, registradoEn={}]",
                            topico,
                            lectura.deviceId(),
                            lectura.codigoMotor(),
                            lectura.temperaturaC(),
                            lectura.humedadRelativaPct(),
                            lectura.origen(),
                            lectura.registradoEn());
                } else {
                    LOG.info(
                            "Lectura MQTT guardada [topico={}, deviceId={}, codigoMotor={}, tempC={}, humPct={}, origen={}, registradoEn={}]",
                            topico,
                            lectura.deviceId(),
                            lectura.codigoMotor(),
                            lectura.temperaturaC(),
                            lectura.humedadRelativaPct(),
                            lectura.origen(),
                            lectura.registradoEn());
                }
            }
            case DUPLICADA -> LOG.info("Lectura MQTT duplicada ignorada en [{}]: {}", topico, resultado.detalle());
            case RECHAZADA_TOPICO_INCONSISTENTE,
                    RECHAZADA_MAQUINA_DESCONOCIDA,
                    RECHAZADA_MAQUINA_NO_OPERATIVA,
                    RECHAZADA_DISPOSITIVO_INCONSISTENTE,
                    RECHAZADA_DISPOSITIVO_INACTIVO ->
                    LOG.warn("Lectura MQTT descartada en [{}]: {}", topico, resultado.detalle());
        }
    }

    Optional<String> extraerCodigoMotor(String topico) {
        if (topico == null || topico.isBlank()) {
            return Optional.empty();
        }
        var matcher = patronTopico.matcher(topico);
        return matcher.matches() ? Optional.of(matcher.group(1)) : Optional.empty();
    }

    static Pattern compilarPatronTopico(String topicoConfigurado) {
        if (topicoConfigurado == null || topicoConfigurado.isBlank()) {
            throw new IllegalArgumentException("Se requiere configurar el tópico MQTT de lecturas");
        }
        String[] segmentos = topicoConfigurado.split("/", -1);
        var regex = new StringBuilder("^");
        int comodines = 0;
        for (int i = 0; i < segmentos.length; i++) {
            if (i > 0) {
                regex.append('/');
            }
            if ("+".equals(segmentos[i])) {
                comodines++;
                regex.append("([^/]+)");
            } else {
                regex.append(Pattern.quote(segmentos[i]));
            }
        }
        if (comodines != 1) {
            throw new IllegalArgumentException(
                    "El tópico MQTT de lecturas debe contener exactamente un comodín '+' para el código del motor: "
                            + topicoConfigurado);
        }
        regex.append('$');
        return Pattern.compile(regex.toString());
    }

    private static LecturaSensor construirLectura(PayloadLecturaMqtt payload, Instant recibidoEn) {
        if (payload == null) {
            throw new IllegalArgumentException("El payload de lectura está vacío");
        }
        Instant registradoEn = (payload.timestamp() == null || payload.timestamp().isBlank())
                ? recibidoEn
                : OffsetDateTime.parse(payload.timestamp()).toInstant();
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

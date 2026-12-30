package com.simap.core.lecturas.infrastructure;

import com.simap.core.lecturas.domain.LecturaActualMotor;
import com.simap.core.lecturas.domain.LecturaRegistrada;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.LongFunction;

class BrokerLecturasSse implements DisposableBean {

    static final String EVENTO_CONECTADO = "conectado";
    static final String EVENTO_LECTURA = "lectura";
    private static final long RECONNECT_TIME_MS = 3_000L;

    private static final Logger LOG = LoggerFactory.getLogger(BrokerLecturasSse.class);

    private final ConcurrentHashMap<String, Set<SseEmitter>> suscriptoresPorMotor = new ConcurrentHashMap<>();
    private final long timeoutMs;
    private final int maxSuscriptoresPorMotor;
    private final LongFunction<SseEmitter> fabricaEmisores;
    private final ScheduledExecutorService planificadorHeartbeat;

    BrokerLecturasSse(LecturasSsePropiedades propiedades) {
        this(propiedades.timeoutMs(), propiedades.maxSuscriptoresPorMotor(), propiedades.heartbeatMs(), SseEmitter::new);
    }

    BrokerLecturasSse(
            long timeoutMs,
            int maxSuscriptoresPorMotor,
            long heartbeatMs,
            LongFunction<SseEmitter> fabricaEmisores) {
        this.timeoutMs = timeoutMs;
        this.maxSuscriptoresPorMotor = maxSuscriptoresPorMotor;
        this.fabricaEmisores = fabricaEmisores;
        if (heartbeatMs > 0) {
            this.planificadorHeartbeat = Executors.newSingleThreadScheduledExecutor(runnable -> {
                Thread hilo = new Thread(runnable, "simap-sse-heartbeat");
                hilo.setDaemon(true);
                return hilo;
            });
            this.planificadorHeartbeat.scheduleWithFixedDelay(
                    this::enviarHeartbeat,
                    heartbeatMs,
                    heartbeatMs,
                    TimeUnit.MILLISECONDS);
        } else {
            this.planificadorHeartbeat = null;
        }
    }

    SseEmitter suscribir(LecturaActualMotor estadoInicial) {
        String codigoInterno = estadoInicial.maquina().codigoInterno();
        SseEmitter emisor = fabricaEmisores.apply(timeoutMs);

        registrarSuscriptor(codigoInterno, emisor);

        emisor.onCompletion(() -> desuscribir(codigoInterno, emisor));
        emisor.onTimeout(() -> {
            desuscribir(codigoInterno, emisor);
            completarSinError(emisor);
        });
        emisor.onError(ex -> desuscribir(codigoInterno, emisor));

        try {
            emisor.send(SseEmitter.event()
                    .name(EVENTO_CONECTADO)
                    .reconnectTime(RECONNECT_TIME_MS)
                    .data(LecturaMotorRespuesta.LecturaActualRespuesta.desde(estadoInicial), MediaType.APPLICATION_JSON));
        } catch (IOException | IllegalStateException ex) {
            desuscribir(codigoInterno, emisor);
            LOG.debug("No se pudo enviar evento inicial SSE para {}: {}", codigoInterno, ex.getMessage());
            completarSinError(emisor);
        }
        return emisor;
    }

    void difundir(LecturaRegistrada lectura) {
        if (lectura == null) {
            return;
        }
        String codigoMotor = lectura.lectura().codigoMotor();
        Set<SseEmitter> emisores = suscriptoresPorMotor.get(codigoMotor);
        if (emisores == null || emisores.isEmpty()) {
            return;
        }

        LecturaMotorRespuesta payload = LecturaMotorRespuesta.desde(lectura);
        String idEvento = lectura.lectura().deviceId() + ":" + lectura.lectura().registradoEn().toEpochMilli();

        for (SseEmitter emisor : emisores) {
            try {
                emisor.send(SseEmitter.event()
                        .id(idEvento)
                        .name(EVENTO_LECTURA)
                        .data(payload, MediaType.APPLICATION_JSON));
            } catch (IOException | IllegalStateException ex) {
                LOG.debug("Cliente SSE desconectado para {}: {}", codigoMotor, ex.getMessage());
                desuscribir(codigoMotor, emisor);
                completarSinError(emisor);
            }
        }
    }

    void enviarHeartbeat() {
        for (var entrada : suscriptoresPorMotor.entrySet()) {
            String codigoMotor = entrada.getKey();
            for (SseEmitter emisor : entrada.getValue()) {
                try {
                    emisor.send(SseEmitter.event().comment("keep-alive"));
                } catch (IOException | IllegalStateException ex) {
                    LOG.debug("Heartbeat SSE fallido para {}, limpiando suscriptor: {}", codigoMotor, ex.getMessage());
                    desuscribir(codigoMotor, emisor);
                    completarSinError(emisor);
                }
            }
        }
    }

    int suscriptoresActivos(String codigoInterno) {
        Set<SseEmitter> emisores = suscriptoresPorMotor.get(codigoInterno);
        return emisores == null ? 0 : emisores.size();
    }

    int totalSuscriptoresActivos() {
        return suscriptoresPorMotor.values().stream()
                .mapToInt(Set::size)
                .sum();
    }

    void completarSuscriptoresDe(String codigoInterno) {
        Set<SseEmitter> emisores = suscriptoresPorMotor.remove(codigoInterno);
        if (emisores != null) {
            for (SseEmitter emisor : emisores) {
                completarSinError(emisor);
            }
        }
    }

    @Override
    public void destroy() {
        if (planificadorHeartbeat != null) {
            planificadorHeartbeat.shutdownNow();
        }
        for (var entrada : suscriptoresPorMotor.entrySet()) {
            for (SseEmitter emisor : entrada.getValue()) {
                completarSinError(emisor);
            }
        }
        suscriptoresPorMotor.clear();
    }

    private void registrarSuscriptor(String codigoInterno, SseEmitter emisor) {
        suscriptoresPorMotor.compute(codigoInterno, (codigo, actuales) -> {
            Set<SseEmitter> conjunto = actuales == null ? ConcurrentHashMap.newKeySet() : actuales;
            if (conjunto.size() >= maxSuscriptoresPorMotor) {
                throw new LimiteSuscriptoresSseException(
                        "Se alcanzó el máximo de " + maxSuscriptoresPorMotor
                                + " conexiones en tiempo real para el motor " + codigoInterno);
            }
            conjunto.add(emisor);
            return conjunto;
        });
    }

    private void desuscribir(String codigoInterno, SseEmitter emisor) {
        suscriptoresPorMotor.computeIfPresent(codigoInterno, (codigo, actuales) -> {
            actuales.remove(emisor);
            return actuales.isEmpty() ? null : actuales;
        });
    }

    private static void completarSinError(SseEmitter emisor) {
        try {
            emisor.complete();
        } catch (IllegalStateException ignored) {
            // El emisor ya se completó o cerró por el contenedor servlet.
        }
    }

    static final class LimiteSuscriptoresSseException extends RuntimeException {
        LimiteSuscriptoresSseException(String message) {
            super(message);
        }
    }
}

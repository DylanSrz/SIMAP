package com.simap.core.lecturas.infrastructure;

import com.simap.core.lecturas.domain.ConsultaLecturasHistoricas;
import com.simap.core.lecturas.domain.LecturaActualMotor;
import com.simap.core.lecturas.domain.LecturaRegistrada;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongFunction;
import java.util.function.Supplier;

class BrokerLecturasSse implements SmartLifecycle {

    static final String EVENTO_CONECTADO = "conectado";
    static final String EVENTO_LECTURA = "lectura";
    static final String NOMBRE_HILO_DIFUSION = "simap-sse-difusion";
    private static final long RECONNECT_TIME_MS = 3_000L;
    private static final int CAPACIDAD_COLA_DIFUSION = 1_024;
    private static final int MAX_PENDIENTES_INICIALES = 64;

    private static final Logger LOG = LoggerFactory.getLogger(BrokerLecturasSse.class);

    private final ConcurrentHashMap<String, Set<SuscriptorSse>> suscriptoresPorMotor = new ConcurrentHashMap<>();
    private final AtomicBoolean enEjecucion = new AtomicBoolean(true);
    private final long timeoutMs;
    private final int maxSuscriptoresPorMotor;
    private final LongFunction<SseEmitter> fabricaEmisores;
    private final Executor ejecutorDifusion;
    private final ExecutorService ejecutorDifusionPropio;
    private final ScheduledExecutorService planificadorHeartbeat;

    BrokerLecturasSse(LecturasSsePropiedades propiedades) {
        this(
                propiedades.timeoutMs(),
                propiedades.maxSuscriptoresPorMotor(),
                propiedades.heartbeatMs(),
                SseEmitter::new,
                crearEjecutorDifusionOrdenado(),
                true);
    }

    BrokerLecturasSse(
            long timeoutMs,
            int maxSuscriptoresPorMotor,
            long heartbeatMs,
            LongFunction<SseEmitter> fabricaEmisores,
            Executor ejecutorDifusion) {
        this(timeoutMs, maxSuscriptoresPorMotor, heartbeatMs, fabricaEmisores, ejecutorDifusion, false);
    }

    private BrokerLecturasSse(
            long timeoutMs,
            int maxSuscriptoresPorMotor,
            long heartbeatMs,
            LongFunction<SseEmitter> fabricaEmisores,
            Executor ejecutorDifusion,
            boolean cerrarEjecutorAlDetener) {
        this.timeoutMs = timeoutMs;
        this.maxSuscriptoresPorMotor = maxSuscriptoresPorMotor;
        this.fabricaEmisores = fabricaEmisores;
        this.ejecutorDifusion = ejecutorDifusion;
        this.ejecutorDifusionPropio = cerrarEjecutorAlDetener && ejecutorDifusion instanceof ExecutorService es
                ? es
                : null;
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

    Optional<SseEmitter> suscribir(
            String codigoInterno,
            Supplier<Optional<LecturaActualMotor>> lectorEstadoInicial) {
        String codigoNormalizado = ConsultaLecturasHistoricas.normalizarCodigoInterno(codigoInterno);
        if (!enEjecucion.get()) {
            throw new ServicioApagandoseException("El servicio se está deteniendo; reconecte en unos segundos");
        }

        SseEmitter emisor = fabricaEmisores.apply(timeoutMs);
        var suscriptor = new SuscriptorSse(codigoNormalizado, emisor);

        // 1) Registrar primero para no perder lecturas mientras se lee el estado inicial en BD
        registrarSuscriptor(codigoNormalizado, suscriptor);
        if (!enEjecucion.get()) {
            cerrarYDesuscribir(suscriptor, true);
            throw new ServicioApagandoseException("El servicio se está deteniendo; reconecte en unos segundos");
        }

        emisor.onCompletion(() -> cerrarYDesuscribir(suscriptor, false));
        emisor.onTimeout(() -> cerrarYDesuscribir(suscriptor, true));
        emisor.onError(ex -> cerrarYDesuscribir(suscriptor, false));

        Optional<LecturaActualMotor> estadoOpt;
        try {
            estadoOpt = lectorEstadoInicial.get();
        } catch (RuntimeException ex) {
            cerrarYDesuscribir(suscriptor, false);
            throw ex;
        }

        if (estadoOpt.isEmpty()) {
            cerrarYDesuscribir(suscriptor, false);
            return Optional.empty();
        }

        LecturaActualMotor estadoInicial = estadoOpt.get();

        // 2) Enviar 'conectado' y luego drenar en orden cualquier lectura que llegó durante la consulta inicial
        synchronized (suscriptor) {
            if (suscriptor.cerrado) {
                return Optional.of(emisor);
            }
            try {
                emisor.send(SseEmitter.event()
                        .name(EVENTO_CONECTADO)
                        .reconnectTime(RECONNECT_TIME_MS)
                        .data(LecturaMotorRespuesta.LecturaActualRespuesta.desde(estadoInicial),
                                MediaType.APPLICATION_JSON));

                LecturaRegistrada referenciaInicial = estadoInicial.ultimaLectura();
                while (!suscriptor.pendientes.isEmpty()) {
                    LecturaRegistrada pendiente = suscriptor.pendientes.pollFirst();
                    if (!esAnteriorOIgualAInicial(pendiente, referenciaInicial)) {
                        enviarEventoLectura(emisor, pendiente);
                    }
                }
                suscriptor.inicializado = true;
            } catch (Exception ex) {
                LOG.debug("No se pudo inicializar stream SSE para {}: {}", codigoNormalizado, ex.getMessage());
                cerrarYDesuscribir(suscriptor, true);
            }
        }
        return Optional.of(emisor);
    }

    void difundir(LecturaRegistrada lectura) {
        if (lectura == null || !enEjecucion.get()) {
            return;
        }
        String codigoMotor = lectura.lectura().codigoMotor();
        Set<SuscriptorSse> suscriptores = suscriptoresPorMotor.get(codigoMotor);
        if (suscriptores == null || suscriptores.isEmpty()) {
            return;
        }
        try {
            ejecutorDifusion.execute(() -> difundirEnEjecutor(lectura));
        } catch (Exception ex) {
            LOG.warn("No se pudo encolar la difusión SSE para {}: {}", codigoMotor, ex.getMessage());
        }
    }

    private void difundirEnEjecutor(LecturaRegistrada lectura) {
        try {
            String codigoMotor = lectura.lectura().codigoMotor();
            Set<SuscriptorSse> suscriptores = suscriptoresPorMotor.get(codigoMotor);
            if (suscriptores == null || suscriptores.isEmpty()) {
                return;
            }
            for (SuscriptorSse suscriptor : suscriptores) {
                entregarASuscriptor(suscriptor, lectura);
            }
        } catch (Exception ex) {
            LOG.warn("Error inesperado al difundir lectura SSE: {}", ex.getMessage());
        }
    }

    private void entregarASuscriptor(SuscriptorSse suscriptor, LecturaRegistrada lectura) {
        synchronized (suscriptor) {
            if (suscriptor.cerrado) {
                return;
            }
            if (!suscriptor.inicializado) {
                if (suscriptor.pendientes.size() >= MAX_PENDIENTES_INICIALES) {
                    suscriptor.pendientes.pollFirst();
                }
                suscriptor.pendientes.addLast(lectura);
                return;
            }
            try {
                enviarEventoLectura(suscriptor.emisor, lectura);
            } catch (Exception ex) {
                LOG.debug("Cliente SSE desconectado para {}: {}", suscriptor.codigoInterno, ex.getMessage());
                cerrarYDesuscribir(suscriptor, true);
            }
        }
    }

    void enviarHeartbeat() {
        for (var entrada : suscriptoresPorMotor.entrySet()) {
            for (SuscriptorSse suscriptor : entrada.getValue()) {
                synchronized (suscriptor) {
                    if (suscriptor.cerrado || !suscriptor.inicializado) {
                        continue;
                    }
                    try {
                        suscriptor.emisor.send(SseEmitter.event().comment("keep-alive"));
                    } catch (Exception ex) {
                        LOG.debug("Heartbeat SSE fallido para {}, limpiando suscriptor: {}",
                                suscriptor.codigoInterno, ex.getMessage());
                        cerrarYDesuscribir(suscriptor, true);
                    }
                }
            }
        }
    }

    int suscriptoresActivos(String codigoInterno) {
        Set<SuscriptorSse> emisores = suscriptoresPorMotor.get(codigoInterno);
        return emisores == null ? 0 : emisores.size();
    }

    int totalSuscriptoresActivos() {
        return suscriptoresPorMotor.values().stream()
                .mapToInt(Set::size)
                .sum();
    }

    void completarSuscriptoresDe(String codigoInterno) {
        Set<SuscriptorSse> suscriptores = suscriptoresPorMotor.remove(codigoInterno);
        if (suscriptores != null) {
            for (SuscriptorSse suscriptor : suscriptores) {
                synchronized (suscriptor) {
                    suscriptor.cerrado = true;
                    suscriptor.pendientes.clear();
                    completarSinError(suscriptor.emisor);
                }
            }
        }
    }

    void vaciarColaDifusion() {
        if (ejecutorDifusionPropio != null && !ejecutorDifusionPropio.isShutdown()) {
            try {
                ejecutorDifusionPropio.submit(() -> {}).get(5, TimeUnit.SECONDS);
            } catch (Exception ex) {
                if (ex instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                LOG.debug("Interrupción al esperar cola de difusión SSE: {}", ex.getMessage());
            }
        }
    }

    @Override
    public void start() {
        enEjecucion.set(true);
    }

    @Override
    public void stop() {
        if (!enEjecucion.compareAndSet(true, false)) {
            return;
        }
        if (planificadorHeartbeat != null) {
            planificadorHeartbeat.shutdownNow();
        }
        if (ejecutorDifusionPropio != null) {
            ejecutorDifusionPropio.shutdownNow();
        }
        for (var entrada : suscriptoresPorMotor.entrySet()) {
            for (SuscriptorSse suscriptor : entrada.getValue()) {
                synchronized (suscriptor) {
                    suscriptor.cerrado = true;
                    suscriptor.pendientes.clear();
                    completarSinError(suscriptor.emisor);
                }
            }
        }
        suscriptoresPorMotor.clear();
    }

    @Override
    public boolean isRunning() {
        return enEjecucion.get();
    }

    /**
     * Fase más alta (DEFAULT_PHASE = Integer.MAX_VALUE) para detener y cerrar todos los SseEmitter
     * ANTES de que WebServerGracefulShutdownLifecycle (DEFAULT_PHASE - 1024) espere peticiones activas.
     */
    @Override
    public int getPhase() {
        return SmartLifecycle.DEFAULT_PHASE;
    }

    private void registrarSuscriptor(String codigoInterno, SuscriptorSse suscriptor) {
        suscriptoresPorMotor.compute(codigoInterno, (codigo, actuales) -> {
            Set<SuscriptorSse> conjunto = actuales == null ? ConcurrentHashMap.newKeySet() : actuales;
            if (conjunto.size() >= maxSuscriptoresPorMotor) {
                throw new LimiteSuscriptoresSseException(
                        "Se alcanzó el máximo de " + maxSuscriptoresPorMotor
                                + " conexiones en tiempo real para el motor " + codigoInterno);
            }
            conjunto.add(suscriptor);
            return conjunto;
        });
    }

    private void cerrarYDesuscribir(SuscriptorSse suscriptor, boolean completarEmisor) {
        synchronized (suscriptor) {
            suscriptor.cerrado = true;
            suscriptor.pendientes.clear();
        }
        suscriptoresPorMotor.computeIfPresent(suscriptor.codigoInterno, (codigo, actuales) -> {
            actuales.remove(suscriptor);
            return actuales.isEmpty() ? null : actuales;
        });
        if (completarEmisor) {
            completarSinError(suscriptor.emisor);
        }
    }

    private static void enviarEventoLectura(SseEmitter emisor, LecturaRegistrada lectura) throws Exception {
        LecturaMotorRespuesta payload = LecturaMotorRespuesta.desde(lectura);
        emisor.send(SseEmitter.event()
                .id(construirIdEvento(lectura))
                .name(EVENTO_LECTURA)
                .data(payload, MediaType.APPLICATION_JSON));
    }

    private static String construirIdEvento(LecturaRegistrada lectura) {
        String deviceIdSeguro = lectura.lectura().deviceId()
                .replace("\r", "")
                .replace("\n", "");
        return deviceIdSeguro + ":" + lectura.lectura().registradoEn().toEpochMilli();
    }

    private static boolean esAnteriorOIgualAInicial(LecturaRegistrada pendiente, LecturaRegistrada inicial) {
        if (inicial == null) {
            return false;
        }
        if (pendiente.lectura().claveIdempotencia().equals(inicial.lectura().claveIdempotencia())) {
            return true;
        }
        return pendiente.lectura().registradoEn().isBefore(inicial.lectura().registradoEn());
    }

    static ExecutorService crearEjecutorDifusionOrdenado() {
        return new ThreadPoolExecutor(
                1,
                1,
                0L,
                TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>(CAPACIDAD_COLA_DIFUSION),
                runnable -> {
                    Thread hilo = new Thread(runnable, NOMBRE_HILO_DIFUSION);
                    hilo.setDaemon(true);
                    return hilo;
                },
                (tarea, pool) -> LOG.warn(
                        "Cola de difusión SSE llena ({}); se descarta notificación en vivo para no frenar ingesta MQTT",
                        CAPACIDAD_COLA_DIFUSION));
    }

    private static void completarSinError(SseEmitter emisor) {
        try {
            emisor.complete();
        } catch (Exception ignored) {
            // El emisor ya se completó o cerró por el contenedor servlet.
        }
    }

    private static final class SuscriptorSse {
        final String codigoInterno;
        final SseEmitter emisor;
        final Deque<LecturaRegistrada> pendientes = new ArrayDeque<>();
        boolean inicializado = false;
        boolean cerrado = false;

        SuscriptorSse(String codigoInterno, SseEmitter emisor) {
            this.codigoInterno = codigoInterno;
            this.emisor = emisor;
        }
    }

    static final class LimiteSuscriptoresSseException extends RuntimeException {
        LimiteSuscriptoresSseException(String message) {
            super(message);
        }
    }

    static final class ServicioApagandoseException extends RuntimeException {
        ServicioApagandoseException(String message) {
            super(message);
        }
    }
}

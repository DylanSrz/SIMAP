package com.simap.core.lecturas.infrastructure;

import com.simap.core.lecturas.domain.ConsultaLecturasHistoricas;
import com.simap.core.lecturas.domain.LecturaActualMotor;
import com.simap.core.lecturas.domain.LecturaRegistrada;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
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
    private static final int CAPACIDAD_COLA_CIERRES = 1_024;
    private static final int MAX_PENDIENTES_INICIALES = 64;

    private static final Logger LOG = LoggerFactory.getLogger(BrokerLecturasSse.class);

    private final ConcurrentHashMap<String, Set<SuscriptorSse>> suscriptoresPorMotor = new ConcurrentHashMap<>();
    private final AtomicBoolean enEjecucion = new AtomicBoolean(true);
    private final AtomicBoolean heartbeatPendiente = new AtomicBoolean();
    private final long timeoutMs;
    private final int maxSuscriptoresPorMotor;
    private final Clock reloj;
    private final LongFunction<SseEmitter> fabricaEmisores;
    private final Executor ejecutorDifusion;
    private final ExecutorService ejecutorDifusionPropio;
    private final Executor ejecutorCierres;
    private final ExecutorService ejecutorCierresPropio;
    private final ScheduledExecutorService planificador;

    BrokerLecturasSse(LecturasSsePropiedades propiedades, Clock reloj) {
        this(propiedades, reloj, SseEmitter::new, crearEjecutorDifusionOrdenado(), crearEjecutorCierres(),
                crearPlanificador(), true);
    }

    BrokerLecturasSse(
            LecturasSsePropiedades propiedades,
            Clock reloj,
            LongFunction<SseEmitter> fabricaEmisores,
            Executor ejecutorDifusion,
            Executor ejecutorCierres,
            ScheduledExecutorService planificador) {
        this(propiedades, reloj, fabricaEmisores, ejecutorDifusion, ejecutorCierres, planificador, false);
    }

    private BrokerLecturasSse(
            LecturasSsePropiedades propiedades,
            Clock reloj,
            LongFunction<SseEmitter> fabricaEmisores,
            Executor ejecutorDifusion,
            Executor ejecutorCierres,
            ScheduledExecutorService planificador,
            boolean cerrarEjecutorAlDetener) {
        this.timeoutMs = propiedades.timeoutMs();
        this.maxSuscriptoresPorMotor = propiedades.maxSuscriptoresPorMotor();
        this.reloj = reloj;
        this.fabricaEmisores = fabricaEmisores;
        this.ejecutorDifusion = ejecutorDifusion;
        this.ejecutorCierres = ejecutorCierres;
        this.planificador = planificador;
        this.ejecutorDifusionPropio = cerrarEjecutorAlDetener && ejecutorDifusion instanceof ExecutorService es
                ? es
                : null;
        this.ejecutorCierresPropio = cerrarEjecutorAlDetener && ejecutorCierres instanceof ExecutorService es
                ? es
                : null;
        long heartbeatMs = propiedades.heartbeatMs();
        if (heartbeatMs > 0) {
            planificador.scheduleWithFixedDelay(
                    this::encolarHeartbeat,
                    heartbeatMs,
                    heartbeatMs,
                    TimeUnit.MILLISECONDS);
        }
    }

    Optional<SseEmitter> suscribir(
            String codigoInterno,
            Instant expiraEn,
            Supplier<Optional<LecturaActualMotor>> lectorEstadoInicial) {
        String codigoNormalizado = ConsultaLecturasHistoricas.normalizarCodigoInterno(codigoInterno);
        comprobarEnEjecucion();
        long restanteMs = Math.max(1, vigenciaRestante(expiraEn).toMillis());
        SseEmitter emisor = fabricaEmisores.apply(timeoutMs == 0 ? restanteMs : Math.min(timeoutMs, restanteMs));
        var suscriptor = new SuscriptorSse(codigoNormalizado, emisor, expiraEn);

        emisor.onCompletion(() -> cerrarYDesuscribir(suscriptor, false));
        emisor.onTimeout(() -> cerrarYDesuscribir(suscriptor, true));
        emisor.onError(ex -> cerrarYDesuscribir(suscriptor, false));

        // Reservamos la plaza antes de consultar PostgreSQL para no perder las lecturas concurrentes.
        synchronized (suscriptor.control) {
            registrarSuscriptor(codigoNormalizado, suscriptor);
            try {
                programarVencimiento(suscriptor);
                comprobarEnEjecucion();
            } catch (RejectedExecutionException | ServicioApagandoseException ex) {
                cerrarYDesuscribir(suscriptor, false);
                throw servicioApagandose();
            }
        }

        try {
            return inicializar(suscriptor, lectorEstadoInicial.get());
        } catch (RuntimeException ex) {
            cerrarYDesuscribir(suscriptor, false);
            throw ex;
        }
    }

    private Optional<SseEmitter> inicializar(SuscriptorSse suscriptor, Optional<LecturaActualMotor> estadoOpt) {
        synchronized (suscriptor) {
            vigenciaRestante(suscriptor.expiraEn);
            comprobarEnEjecucion();
            if (estadoOpt.isEmpty()) {
                cerrarYDesuscribir(suscriptor, false);
                return Optional.empty();
            }
            LecturaActualMotor estadoInicial = estadoOpt.get();
            try {
                enviarSiVigente(suscriptor, SseEmitter.event()
                        .name(EVENTO_CONECTADO)
                        .reconnectTime(RECONNECT_TIME_MS)
                        .data(LecturaMotorRespuesta.LecturaActualRespuesta.desde(estadoInicial),
                                MediaType.APPLICATION_JSON));

                LecturaRegistrada referenciaInicial = estadoInicial.ultimaLectura();
                LecturaRegistrada pendiente;
                while ((pendiente = sacarPendiente(suscriptor)) != null) {
                    if (!esAnteriorOIgualAInicial(pendiente, referenciaInicial)) {
                        enviarSiVigente(suscriptor, eventoLectura(pendiente));
                    }
                }
                suscriptor.inicializado = !suscriptor.cerrado;
            } catch (Exception ex) {
                LOG.debug("No se pudo inicializar stream SSE para {}: {}", suscriptor.codigoInterno, ex.getMessage());
                cerrarYDesuscribir(suscriptor, true);
            }
            vigenciaRestante(suscriptor.expiraEn);
        }
        return Optional.of(suscriptor.emisor);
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
        } catch (RejectedExecutionException ex) {
            LOG.warn("Cola de difusión SSE llena ({}); se descarta notificación en vivo para no frenar ingesta MQTT",
                    CAPACIDAD_COLA_DIFUSION);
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
                synchronized (suscriptor.control) {
                    if (!suscriptor.cerrado) {
                        if (suscriptor.pendientes.size() >= MAX_PENDIENTES_INICIALES) {
                            suscriptor.pendientes.pollFirst();
                        }
                        suscriptor.pendientes.addLast(lectura);
                    }
                }
                return;
            }
            try {
                enviarSiVigente(suscriptor, eventoLectura(lectura));
            } catch (Exception ex) {
                LOG.debug("Cliente SSE desconectado para {}: {}", suscriptor.codigoInterno, ex.getMessage());
                cerrarYDesuscribir(suscriptor, true);
            }
        }
    }

    private static LecturaRegistrada sacarPendiente(SuscriptorSse suscriptor) {
        synchronized (suscriptor.control) {
            return suscriptor.pendientes.pollFirst();
        }
    }

    private void encolarHeartbeat() {
        if (!enEjecucion.get() || !heartbeatPendiente.compareAndSet(false, true)) {
            return;
        }
        try {
            ejecutorDifusion.execute(() -> {
                try {
                    enviarHeartbeat();
                } finally {
                    heartbeatPendiente.set(false);
                }
            });
        } catch (RejectedExecutionException ex) {
            heartbeatPendiente.set(false);
            LOG.debug("Se omitió un heartbeat SSE porque la difusión no admite más tareas");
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
                        enviarSiVigente(suscriptor, SseEmitter.event().comment("keep-alive"));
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
            suscriptores.forEach(suscriptor -> cerrarYDesuscribir(suscriptor, true));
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
        planificador.shutdownNow();
        if (ejecutorDifusionPropio != null) {
            ejecutorDifusionPropio.shutdownNow();
        }
        suscriptoresPorMotor.keySet().forEach(this::completarSuscriptoresDe);
        if (ejecutorCierresPropio != null) {
            ejecutorCierresPropio.shutdown();
        }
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
            comprobarEnEjecucion();
            vigenciaRestante(suscriptor.expiraEn);
            Set<SuscriptorSse> conjunto = actuales == null ? ConcurrentHashMap.newKeySet() : actuales;
            if (conjunto.size() >= maxSuscriptoresPorMotor) {
                throw new LimiteSuscriptoresSseException(
                        "Se alcanzó el máximo de " + maxSuscriptoresPorMotor
                                + " conexiones en tiempo real para el motor " + codigoInterno);
            }
            vigenciaRestante(suscriptor.expiraEn);
            conjunto.add(suscriptor);
            return conjunto;
        });
    }

    private void cerrarYDesuscribir(SuscriptorSse suscriptor, boolean completarEmisor) {
        cerrarYDesuscribir(suscriptor, completarEmisor, Runnable::run);
    }

    private void cerrarYDesuscribir(SuscriptorSse suscriptor, boolean completarEmisor, Executor ejecutorCierre) {
        boolean completarAhora;
        synchronized (suscriptor.control) {
            if (suscriptor.cerrado) {
                return;
            }
            suscriptor.cerrado = true;
            suscriptor.pendientes.clear();
            if (suscriptor.vencimiento != null) {
                suscriptor.vencimiento.cancel(false);
            }
            // La escritura admitida completa el emisor al terminar, sin retener la plaza.
            suscriptor.completarAlTerminar = completarEmisor && suscriptor.enviando;
            completarAhora = completarEmisor && !suscriptor.enviando;
            suscriptoresPorMotor.computeIfPresent(suscriptor.codigoInterno, (codigo, actuales) -> {
                actuales.remove(suscriptor);
                return actuales.isEmpty() ? null : actuales;
            });
        }
        if (completarAhora) {
            try {
                ejecutorCierre.execute(() -> completarSinError(suscriptor.emisor));
            } catch (RejectedExecutionException ex) {
                LOG.warn("Cierre SSE delegado al timeout del contenedor porque la cola de cierres no admite más tareas");
            }
        }
    }

    private void programarVencimiento(SuscriptorSse suscriptor) {
        long espera = Math.max(0, Duration.between(reloj.instant(), suscriptor.expiraEn).toNanos());
        suscriptor.vencimiento = planificador.schedule(() -> {
            synchronized (suscriptor.control) {
                if (suscriptor.cerrado || !enEjecucion.get()) {
                    return;
                }
                if (!reloj.instant().isBefore(suscriptor.expiraEn)) {
                    cerrarYDesuscribir(suscriptor, true, ejecutorCierres);
                } else {
                    // Si se ajustó el reloj hacia atrás, volvemos a calcular el tiempo restante.
                    try {
                        programarVencimiento(suscriptor);
                    } catch (RejectedExecutionException ex) {
                        cerrarYDesuscribir(suscriptor, true, ejecutorCierres);
                    }
                }
            }
        }, espera, TimeUnit.NANOSECONDS);
    }

    private Duration vigenciaRestante(Instant expiraEn) {
        Duration restante = Duration.between(reloj.instant(), expiraEn);
        if (restante.isZero() || restante.isNegative()) {
            throw new VigenciaSseAgotadaException();
        }
        return restante;
    }

    private void comprobarEnEjecucion() {
        if (!enEjecucion.get()) {
            throw servicioApagandose();
        }
    }

    private static ServicioApagandoseException servicioApagandose() {
        return new ServicioApagandoseException("El servicio se está deteniendo; reconecte en unos segundos");
    }

    private void enviarSiVigente(SuscriptorSse suscriptor, SseEmitter.SseEventBuilder evento) throws Exception {
        boolean admitido;
        synchronized (suscriptor.control) {
            admitido = !suscriptor.cerrado && enEjecucion.get()
                    && reloj.instant().isBefore(suscriptor.expiraEn);
            suscriptor.enviando = admitido;
        }
        if (!admitido) {
            cerrarYDesuscribir(suscriptor, true);
            return;
        }
        try {
            suscriptor.emisor.send(evento);
        } finally {
            boolean completar;
            synchronized (suscriptor.control) {
                suscriptor.enviando = false;
                completar = suscriptor.completarAlTerminar;
                suscriptor.completarAlTerminar = false;
            }
            if (completar) {
                completarSinError(suscriptor.emisor);
            }
        }
    }

    private static SseEmitter.SseEventBuilder eventoLectura(LecturaRegistrada lectura) {
        return SseEmitter.event()
                .id(construirIdEvento(lectura))
                .name(EVENTO_LECTURA)
                .data(LecturaMotorRespuesta.desde(lectura), MediaType.APPLICATION_JSON);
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
                });
    }

    private static ExecutorService crearEjecutorCierres() {
        return new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>(CAPACIDAD_COLA_CIERRES), runnable -> {
                    Thread hilo = new Thread(runnable, "simap-sse-cierres");
                    hilo.setDaemon(true);
                    return hilo;
                });
    }

    private static ScheduledExecutorService crearPlanificador() {
        var planificador = new ScheduledThreadPoolExecutor(1, runnable -> {
            Thread hilo = new Thread(runnable, "simap-sse-temporizacion");
            hilo.setDaemon(true);
            return hilo;
        });
        planificador.setRemoveOnCancelPolicy(true);
        return planificador;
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
        final Instant expiraEn;
        // El control de vigencia y limpieza nunca se mantiene durante una escritura SSE.
        final Object control = new Object();
        final Deque<LecturaRegistrada> pendientes = new ArrayDeque<>();
        ScheduledFuture<?> vencimiento;
        boolean inicializado = false;
        volatile boolean cerrado;
        boolean enviando;
        boolean completarAlTerminar;

        SuscriptorSse(String codigoInterno, SseEmitter emisor, Instant expiraEn) {
            this.codigoInterno = codigoInterno;
            this.emisor = emisor;
            this.expiraEn = expiraEn;
        }
    }

    static final class VigenciaSseAgotadaException extends RuntimeException {}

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

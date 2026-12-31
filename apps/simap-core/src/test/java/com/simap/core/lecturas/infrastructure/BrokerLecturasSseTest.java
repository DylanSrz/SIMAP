package com.simap.core.lecturas.infrastructure;

import com.simap.core.lecturas.domain.EstadoMaquina;
import com.simap.core.lecturas.domain.LecturaActualMotor;
import com.simap.core.lecturas.domain.LecturaRegistrada;
import com.simap.core.lecturas.domain.LecturaSensor;
import com.simap.core.lecturas.domain.MaquinaMonitoreada;
import com.simap.core.lecturas.domain.OrigenLectura;
import com.simap.core.lecturas.domain.UmbralesMotor;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.web.context.WebServerGracefulShutdownLifecycle;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.LongFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class BrokerLecturasSseTest {

    private static final Instant T1 = Instant.parse("2026-12-27T18:00:00Z");
    private static final Instant T2 = Instant.parse("2026-12-27T18:00:05Z");
    private static final Instant T3 = Instant.parse("2026-12-27T18:00:10Z");
    private static final Instant EXPIRA_EN = T1.plusSeconds(900);
    private static final LecturaActualMotor ESTADO = new LecturaActualMotor(
            new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES), null);

    @Test
    void enviaEventoInicialYDifundeSoloALosSuscriptoresDelMotorCorrespondiente() {
        List<EmisorPrueba> emisores = new ArrayList<>();
        var broker = crearBroker(5, timeout -> {
            var emisor = new EmisorPrueba(timeout);
            emisores.add(emisor);
            return emisor;
        }, Runnable::run);

        var mot001 = new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES);
        var mot002 = new MaquinaMonitoreada(2L, "MOT-002", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES);

        assertTrue(broker.suscribir("MOT-001", EXPIRA_EN, () -> Optional.of(new LecturaActualMotor(mot001, null))).isPresent());
        assertTrue(broker.suscribir("MOT-002", EXPIRA_EN, () -> Optional.of(new LecturaActualMotor(mot002, null))).isPresent());

        assertEquals(1, broker.suscriptoresActivos("MOT-001"));
        assertEquals(1, broker.suscriptoresActivos("MOT-002"));
        assertEquals(1, emisores.get(0).eventos.size());
        assertEquals(1, emisores.get(1).eventos.size());

        broker.difundir(lecturaRegistrada(1L, "MOT-001", "48.50", T1));

        assertEquals(2, emisores.get(0).eventos.size());
        assertEquals(1, emisores.get(1).eventos.size());

        broker.stop();
        assertFalse(broker.isRunning());
        assertEquals(0, broker.totalSuscriptoresActivos());
        assertTrue(emisores.get(0).completado);
        assertTrue(emisores.get(1).completado);
        assertThrows(
                BrokerLecturasSse.ServicioApagandoseException.class,
                () -> broker.suscribir("MOT-001", EXPIRA_EN, () -> Optional.of(new LecturaActualMotor(mot001, null))));
    }

    @Test
    void seDetieneEnFaseSuperiorAlApagadoOrdenadoDelServidorWeb() {
        var broker = crearBroker(5, EmisorPrueba::new, Runnable::run);

        assertTrue(broker.isRunning());
        assertTrue(broker.getPhase() > WebServerGracefulShutdownLifecycle.SMART_LIFECYCLE_PHASE);
    }

    @Test
    void enviaConectadoAntesQueLecturasConcurrentesYEvitaRetrocesosODuplicados() {
        List<EmisorPrueba> emisores = new ArrayList<>();
        var broker = crearBroker(5, timeout -> {
            var emisor = new EmisorPrueba(timeout);
            emisores.add(emisor);
            return emisor;
        }, Runnable::run);

        var mot001 = new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES);
        var lecturaAntigua = lecturaRegistrada(1L, "MOT-001", "40.00", T1);
        var lecturaInicial = lecturaRegistrada(1L, "MOT-001", "50.00", T2);
        var lecturaNueva = lecturaRegistrada(1L, "MOT-001", "60.00", T3);

        // Durante la lectura inicial en BD llegan tres eventos concurrentes:
        // uno anterior (T1), uno idéntico al inicial (T2) y uno posterior (T3).
        broker.suscribir("MOT-001", EXPIRA_EN, () -> {
            broker.difundir(lecturaAntigua);
            broker.difundir(lecturaInicial);
            broker.difundir(lecturaNueva);
            return Optional.of(new LecturaActualMotor(mot001, lecturaInicial));
        });

        List<String> recibidos = emisores.getFirst().eventos;
        assertEquals(2, recibidos.size());
        assertTrue(recibidos.get(0).contains("event:conectado"));
        assertTrue(recibidos.get(1).contains("event:lectura"));
    }

    @Test
    void liberaSuscriptorCuandoLaMaquinaNoExiste() {
        var broker = crearBroker(5, EmisorPrueba::new, Runnable::run);

        var resultado = broker.suscribir("MOT-404", EXPIRA_EN, Optional::empty);

        assertTrue(resultado.isEmpty());
        assertEquals(0, broker.totalSuscriptoresActivos());
    }

    @Test
    void limpiaSuscriptorDesconectadoOConErrorInesperadoSinAfectarAOtrosClientes() {
        List<EmisorPrueba> emisores = new ArrayList<>();
        var broker = crearBroker(5, timeout -> {
            var emisor = new EmisorPrueba(timeout);
            emisores.add(emisor);
            return emisor;
        }, Runnable::run);

        var mot001 = new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES);
        broker.suscribir("MOT-001", EXPIRA_EN, () -> Optional.of(new LecturaActualMotor(mot001, null)));
        broker.suscribir("MOT-001", EXPIRA_EN, () -> Optional.of(new LecturaActualMotor(mot001, null)));
        broker.suscribir("MOT-001", EXPIRA_EN, () -> Optional.of(new LecturaActualMotor(mot001, null)));

        emisores.get(0).falloEnSiguienteEnvio = new IOException("Conexión cerrada por el cliente");
        emisores.get(1).falloEnSiguienteEnvio = new IllegalArgumentException("Error inesperado al serializar");

        // No debe propagar ninguna excepción y el tercer cliente debe recibir el evento
        broker.difundir(lecturaRegistrada(1L, "MOT-001", "48.50", T1));

        assertEquals(1, broker.suscriptoresActivos("MOT-001"));
        assertTrue(emisores.get(0).completado);
        assertTrue(emisores.get(1).completado);
        assertEquals(2, emisores.get(2).eventos.size());
    }

    @Test
    void difundeEnHiloPropioYConservaOrdenDeLecturas() {
        List<String> hilosDifusion = new CopyOnWriteArrayList<>();
        List<EmisorPrueba> emisores = new ArrayList<>();
        var ejecutorReal = BrokerLecturasSse.crearEjecutorDifusionOrdenado();
        var broker = crearBroker(5, timeout -> {
                    var emisor = new EmisorPrueba(timeout) {
                        @Override
                        public void send(SseEventBuilder builder) throws IOException {
                            hilosDifusion.add(Thread.currentThread().getName());
                            super.send(builder);
                        }
                    };
                    emisores.add(emisor);
                    return emisor;
                },
                ejecutorReal);
        try {
            var mot001 = new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES);
            broker.suscribir("MOT-001", EXPIRA_EN, () -> Optional.of(new LecturaActualMotor(mot001, null)));

            broker.difundir(lecturaRegistrada(1L, "MOT-001", "48.50", T1));
            broker.difundir(lecturaRegistrada(1L, "MOT-001", "52.00", T2));
            ejecutorReal.submit(() -> {}).get(5, java.util.concurrent.TimeUnit.SECONDS);

            assertEquals(3, hilosDifusion.size());
            assertEquals(BrokerLecturasSse.NOMBRE_HILO_DIFUSION, hilosDifusion.get(1));
            assertEquals(BrokerLecturasSse.NOMBRE_HILO_DIFUSION, hilosDifusion.get(2));
            assertTrue(emisores.getFirst().eventos.get(1).contains("48.50"));
            assertTrue(emisores.getFirst().eventos.get(2).contains("52.00"));
        } catch (Exception ex) {
            throw new AssertionError("Error al verificar difusión ordenada en hilo propio", ex);
        } finally {
            broker.stop();
            ejecutorReal.shutdownNow();
        }
    }

    @Test
    void aplicaLimiteDeSuscriptoresPorMotorYLiberaAlCompletarse() {
        List<EmisorPrueba> emisores = new ArrayList<>();
        var broker = crearBroker(1, timeout -> {
            var emisor = new EmisorPrueba(timeout);
            emisores.add(emisor);
            return emisor;
        }, Runnable::run);

        var mot001 = new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES);
        var estado = new LecturaActualMotor(mot001, null);

        broker.suscribir("MOT-001", EXPIRA_EN, () -> Optional.of(estado));
        assertThrows(
                BrokerLecturasSse.LimiteSuscriptoresSseException.class,
                () -> broker.suscribir("MOT-001", EXPIRA_EN, () -> Optional.of(estado)));

        emisores.getFirst().dispararCompletion();
        assertEquals(0, broker.suscriptoresActivos("MOT-001"));

        broker.suscribir("MOT-001", EXPIRA_EN, () -> Optional.of(estado));
        assertEquals(1, broker.suscriptoresActivos("MOT-001"));
    }

    @Test
    void enviaHeartbeatYLimpiaEmisoresRotos() {
        List<EmisorPrueba> emisores = new ArrayList<>();
        var broker = crearBroker(5, timeout -> {
            var emisor = new EmisorPrueba(timeout);
            emisores.add(emisor);
            return emisor;
        }, Runnable::run);

        var mot001 = new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES);
        broker.suscribir("MOT-001", EXPIRA_EN, () -> Optional.of(new LecturaActualMotor(mot001, null)));
        broker.suscribir("MOT-001", EXPIRA_EN, () -> Optional.of(new LecturaActualMotor(mot001, null)));
        emisores.get(0).falloEnSiguienteEnvio = new IOException("Conexión cerrada");

        broker.enviarHeartbeat();

        assertEquals(1, broker.suscriptoresActivos("MOT-001"));
        assertEquals(2, emisores.get(1).eventos.size());
    }

    @Test
    void rechazaAntesDeRegistrarSiElJwtVenceMientrasSePreparaElEmisor() {
        var ahora = new AtomicReference<>(T1);
        var planificador = mock(ScheduledExecutorService.class);
        var broker = new BrokerLecturasSse(new LecturasSsePropiedades(30_000, 1, 0), reloj(ahora), timeout -> {
            ahora.set(T2);
            return new EmisorPrueba(timeout);
        }, Runnable::run, Runnable::run, planificador);

        assertThrows(BrokerLecturasSse.VigenciaSseAgotadaException.class,
                () -> broker.suscribir("MOT-001", T2, () -> {
                    throw new AssertionError("No se debe consultar el estado inicial de un stream vencido");
                }));
        assertEquals(0, broker.totalSuscriptoresActivos());
        verifyNoInteractions(planificador);
    }

    @Test
    void cierraAlVencerSinLecturasNiHeartbeatInclusoConTimeoutDeshabilitado() {
        var ahora = new AtomicReference<>(T1);
        var planificador = mock(ScheduledExecutorService.class);
        var broker = new BrokerLecturasSse(new LecturasSsePropiedades(0, 1, 0), reloj(ahora),
                EmisorPrueba::new, Runnable::run, Runnable::run, planificador);
        var emisor = (EmisorPrueba) broker.suscribir("MOT-001", T2, () -> Optional.of(ESTADO)).orElseThrow();
        var vencimiento = ArgumentCaptor.forClass(Runnable.class);
        verify(planificador).schedule(vencimiento.capture(), eq(5_000_000_000L), eq(TimeUnit.NANOSECONDS));
        assertEquals(5_000L, emisor.getTimeout());

        ahora.set(T2);
        vencimiento.getValue().run();
        emisor.dispararCompletion();

        assertEquals(0, broker.totalSuscriptoresActivos());
        assertEquals(1, emisor.vecesCompletado);
        assertEquals(1, emisor.eventos.size());
    }

    @Test
    void liberaLaReservaSinEmitirSiElJwtVenceDuranteLaConsultaInicial() {
        var ahora = new AtomicReference<>(T1);
        var emisor = new EmisorPrueba(5000);
        var planificador = mock(ScheduledExecutorService.class);
        var alarma = mock(ScheduledFuture.class);
        doReturn(alarma).when(planificador).schedule(any(Runnable.class), anyLong(), eq(TimeUnit.NANOSECONDS));
        var broker = new BrokerLecturasSse(new LecturasSsePropiedades(30_000, 1, 0), reloj(ahora),
                timeout -> emisor, Runnable::run, Runnable::run, planificador);

        assertThrows(BrokerLecturasSse.VigenciaSseAgotadaException.class,
                () -> broker.suscribir("MOT-001", T2, () -> {
                    assertEquals(1, broker.totalSuscriptoresActivos());
                    ahora.set(T2);
                    return Optional.of(ESTADO);
                }));

        verify(alarma).cancel(false);
        assertEquals(0, broker.totalSuscriptoresActivos());
        assertTrue(emisor.eventos.isEmpty());
    }

    @Test
    void unTimeoutAnteriorCancelaLaAlarmaYUnVencimientoTardioNoRepiteElCierre() {
        var ahora = new AtomicReference<>(T1);
        var planificador = mock(ScheduledExecutorService.class);
        var alarma = mock(ScheduledFuture.class);
        doReturn(alarma).when(planificador).schedule(any(Runnable.class), anyLong(), eq(TimeUnit.NANOSECONDS));
        var broker = new BrokerLecturasSse(new LecturasSsePropiedades(2_000, 1, 0), reloj(ahora),
                EmisorPrueba::new, Runnable::run, Runnable::run, planificador);
        var emisor = (EmisorPrueba) broker.suscribir("MOT-001", T2, () -> Optional.of(ESTADO)).orElseThrow();
        var vencimiento = ArgumentCaptor.forClass(Runnable.class);
        verify(planificador).schedule(vencimiento.capture(), eq(5_000_000_000L), eq(TimeUnit.NANOSECONDS));
        assertEquals(2_000L, emisor.getTimeout());

        ahora.set(T1.plusSeconds(2));
        emisor.dispararTimeout();
        verify(alarma).cancel(false);
        ahora.set(T2);
        vencimiento.getValue().run();

        assertEquals(0, broker.totalSuscriptoresActivos());
        assertEquals(1, emisor.vecesCompletado);
    }

    @Test
    void descartaLaLecturaEncoladaSiLaEntregaComienzaAlVencerElJwt() {
        var ahora = new AtomicReference<>(T1);
        var cola = new ArrayList<Runnable>();
        var broker = new BrokerLecturasSse(new LecturasSsePropiedades(30_000, 1, 0), reloj(ahora),
                EmisorPrueba::new, cola::add, Runnable::run, mock(ScheduledExecutorService.class));
        var emisor = (EmisorPrueba) broker.suscribir("MOT-001", T2, () -> Optional.of(ESTADO)).orElseThrow();

        broker.difundir(lecturaRegistrada(1L, "MOT-001", "48.50", T1));
        ahora.set(T2);
        cola.getFirst().run();

        assertEquals(1, emisor.eventos.size());
        assertEquals(0, broker.totalSuscriptoresActivos());
        assertEquals(1, emisor.vecesCompletado);
    }

    @Test
    void descartaElHeartbeatAlVencerAunqueLaAlarmaTodaviaNoSeHayaEjecutado() {
        var ahora = new AtomicReference<>(T1);
        var broker = new BrokerLecturasSse(new LecturasSsePropiedades(30_000, 1, 0), reloj(ahora),
                EmisorPrueba::new, Runnable::run, Runnable::run, mock(ScheduledExecutorService.class));
        var emisor = (EmisorPrueba) broker.suscribir("MOT-001", T2, () -> Optional.of(ESTADO)).orElseThrow();

        ahora.set(T2);
        broker.enviarHeartbeat();

        assertEquals(1, emisor.eventos.size());
        assertEquals(0, broker.totalSuscriptoresActivos());
        assertEquals(1, emisor.vecesCompletado);
    }

    @Test
    void evitaEmitirLaColaInicialSiElJwtVenceDuranteElEnvioDeConectado() {
        var ahora = new AtomicReference<>(T1);
        var emisor = new EmisorPrueba(5_000) {
            @Override
            public void send(SseEventBuilder builder) throws IOException {
                super.send(builder);
                ahora.set(T2);
            }
        };
        var broker = new BrokerLecturasSse(new LecturasSsePropiedades(30_000, 1, 0), reloj(ahora),
                timeout -> emisor, Runnable::run, Runnable::run, mock(ScheduledExecutorService.class));

        assertThrows(BrokerLecturasSse.VigenciaSseAgotadaException.class,
                () -> broker.suscribir("MOT-001", T2, () -> {
                    broker.difundir(lecturaRegistrada(1L, "MOT-001", "48.50", T1));
                    return Optional.of(ESTADO);
                }));

        assertEquals(1, emisor.eventos.size());
        assertEquals(0, broker.totalSuscriptoresActivos());
        assertEquals(1, emisor.vecesCompletado);
    }

    @Test
    void venceElSegundoSuscriptorMientrasElPrimeroTieneUnHeartbeatBloqueado() throws Exception {
        var ahora = new AtomicReference<>(T1);
        var escrituraIniciada = new CountDownLatch(1);
        var liberarEscritura = new CountDownLatch(1);
        var segundoCerrado = new CountDownLatch(1);
        var primerEmisor = new EmisorPrueba(5_000) {
            @Override
            public void send(SseEventBuilder builder) throws IOException {
                if (!eventos.isEmpty()) {
                    escrituraIniciada.countDown();
                    try {
                        if (!liberarEscritura.await(15, TimeUnit.SECONDS)) {
                            throw new IOException("No se liberó la escritura de prueba");
                        }
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                        throw new IOException(ex);
                    }
                }
                super.send(builder);
            }
        };
        var segundoEmisor = new EmisorPrueba(10_000) {
            @Override
            public void complete() {
                super.complete();
                segundoCerrado.countDown();
            }
        };
        var planificador = mock(ScheduledExecutorService.class);
        var difusion = BrokerLecturasSse.crearEjecutorDifusionOrdenado();
        var cierres = Executors.newSingleThreadExecutor();
        var hiloTemporizacion = Executors.newSingleThreadExecutor();
        var emisores = List.of(primerEmisor, segundoEmisor).iterator();
        var broker = new BrokerLecturasSse(new LecturasSsePropiedades(30_000, 2, 1_000), reloj(ahora),
                timeout -> emisores.next(), difusion, cierres, planificador);
        try {
            broker.suscribir("MOT-001", T2, () -> Optional.of(ESTADO));
            broker.suscribir("MOT-001", T3, () -> Optional.of(ESTADO));
            var pulso = ArgumentCaptor.forClass(Runnable.class);
            var primerVencimiento = ArgumentCaptor.forClass(Runnable.class);
            var segundoVencimiento = ArgumentCaptor.forClass(Runnable.class);
            verify(planificador).scheduleWithFixedDelay(pulso.capture(), eq(1_000L), eq(1_000L), eq(TimeUnit.MILLISECONDS));
            verify(planificador).schedule(primerVencimiento.capture(), eq(5_000_000_000L), eq(TimeUnit.NANOSECONDS));
            verify(planificador).schedule(segundoVencimiento.capture(), eq(10_000_000_000L), eq(TimeUnit.NANOSECONDS));

            hiloTemporizacion.submit(pulso.getValue()).get(5, TimeUnit.SECONDS);
            assertTrue(escrituraIniciada.await(5, TimeUnit.SECONDS));
            ahora.set(T3);
            hiloTemporizacion.submit(() -> {
                primerVencimiento.getValue().run();
                segundoVencimiento.getValue().run();
            }).get(5, TimeUnit.SECONDS);

            assertTrue(segundoCerrado.await(5, TimeUnit.SECONDS));
            assertEquals(0, broker.totalSuscriptoresActivos());
            assertEquals(1, liberarEscritura.getCount());
            assertFalse(primerEmisor.completado);

            liberarEscritura.countDown();
            difusion.submit(() -> {}).get(5, TimeUnit.SECONDS);
            assertEquals(1, primerEmisor.vecesCompletado);
            assertEquals(1, segundoEmisor.vecesCompletado);
        } finally {
            liberarEscritura.countDown();
            broker.stop();
            difusion.shutdownNow();
            cierres.shutdownNow();
            hiloTemporizacion.shutdownNow();
        }
    }

    private static BrokerLecturasSse crearBroker(int limite, LongFunction<SseEmitter> fabrica, Executor ejecutor) {
        return new BrokerLecturasSse(new LecturasSsePropiedades(30_000, limite, 0), Clock.fixed(T1, ZoneOffset.UTC),
                fabrica, ejecutor, Runnable::run, mock(ScheduledExecutorService.class));
    }

    private static Clock reloj(AtomicReference<Instant> ahora) {
        Clock reloj = mock(Clock.class);
        when(reloj.instant()).thenAnswer(invocacion -> ahora.get());
        return reloj;
    }

    private static LecturaRegistrada lecturaRegistrada(
            long maquinaId,
            String codigoMotor,
            String tempC,
            Instant registradoEn) {
        var sensor = new LecturaSensor(
                "esp32-" + codigoMotor.toLowerCase(),
                codigoMotor,
                new BigDecimal(tempC),
                new BigDecimal("57.20"),
                registradoEn,
                registradoEn.plusSeconds(1),
                OrigenLectura.ESP32,
                Map.of());
        return new LecturaRegistrada(maquinaId, 10L, sensor, false);
    }

    private static class EmisorPrueba extends SseEmitter {
        final List<String> eventos = new CopyOnWriteArrayList<>();
        Exception falloEnSiguienteEnvio;
        boolean completado = false;
        int vecesCompletado = 0;
        private Runnable callbackCompletion;
        private Runnable callbackTimeout;

        EmisorPrueba(long timeout) {
            super(timeout);
        }

        @Override
        public void send(SseEventBuilder builder) throws IOException {
            if (falloEnSiguienteEnvio != null) {
                Exception ex = falloEnSiguienteEnvio;
                falloEnSiguienteEnvio = null;
                if (ex instanceof IOException io) {
                    throw io;
                }
                if (ex instanceof RuntimeException runtime) {
                    throw runtime;
                }
                throw new IllegalStateException(ex);
            }
            var texto = new StringBuilder();
            for (var item : builder.build()) {
                texto.append(item.getData());
            }
            eventos.add(texto.toString());
        }

        @Override
        public void onCompletion(Runnable callback) {
            this.callbackCompletion = callback;
            super.onCompletion(callback);
        }

        @Override
        public void onTimeout(Runnable callback) {
            this.callbackTimeout = callback;
            super.onTimeout(callback);
        }

        @Override
        public void complete() {
            this.completado = true;
            this.vecesCompletado++;
            super.complete();
        }

        void dispararTimeout() {
            callbackTimeout.run();
        }

        void dispararCompletion() {
            if (callbackCompletion != null) {
                callbackCompletion.run();
            }
        }
    }
}

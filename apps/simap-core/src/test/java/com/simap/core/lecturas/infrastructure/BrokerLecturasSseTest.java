package com.simap.core.lecturas.infrastructure;

import com.simap.core.lecturas.domain.EstadoMaquina;
import com.simap.core.lecturas.domain.LecturaActualMotor;
import com.simap.core.lecturas.domain.LecturaRegistrada;
import com.simap.core.lecturas.domain.LecturaSensor;
import com.simap.core.lecturas.domain.MaquinaMonitoreada;
import com.simap.core.lecturas.domain.OrigenLectura;
import com.simap.core.lecturas.domain.UmbralesMotor;
import org.junit.jupiter.api.Test;
import org.springframework.boot.web.context.WebServerGracefulShutdownLifecycle;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BrokerLecturasSseTest {

    private static final Instant T1 = Instant.parse("2026-12-27T18:00:00Z");
    private static final Instant T2 = Instant.parse("2026-12-27T18:00:05Z");
    private static final Instant T3 = Instant.parse("2026-12-27T18:00:10Z");

    @Test
    void enviaEventoInicialYDifundeSoloALosSuscriptoresDelMotorCorrespondiente() {
        List<EmisorPrueba> emisores = new ArrayList<>();
        var broker = new BrokerLecturasSse(30_000L, 5, 0L, timeout -> {
            var emisor = new EmisorPrueba(timeout);
            emisores.add(emisor);
            return emisor;
        }, Runnable::run);

        var mot001 = new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES);
        var mot002 = new MaquinaMonitoreada(2L, "MOT-002", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES);

        assertTrue(broker.suscribir("MOT-001", () -> Optional.of(new LecturaActualMotor(mot001, null))).isPresent());
        assertTrue(broker.suscribir("MOT-002", () -> Optional.of(new LecturaActualMotor(mot002, null))).isPresent());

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
                () -> broker.suscribir("MOT-001", () -> Optional.of(new LecturaActualMotor(mot001, null))));
    }

    @Test
    void seDetieneEnFaseSuperiorAlApagadoOrdenadoDelServidorWeb() {
        var broker = new BrokerLecturasSse(30_000L, 5, 0L, EmisorPrueba::new, Runnable::run);

        assertTrue(broker.isRunning());
        assertTrue(broker.getPhase() > WebServerGracefulShutdownLifecycle.SMART_LIFECYCLE_PHASE);
    }

    @Test
    void enviaConectadoAntesQueLecturasConcurrentesYEvitaRetrocesosODuplicados() {
        List<EmisorPrueba> emisores = new ArrayList<>();
        var broker = new BrokerLecturasSse(30_000L, 5, 0L, timeout -> {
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
        broker.suscribir("MOT-001", () -> {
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
        var broker = new BrokerLecturasSse(30_000L, 5, 0L, EmisorPrueba::new, Runnable::run);

        var resultado = broker.suscribir("MOT-404", Optional::empty);

        assertTrue(resultado.isEmpty());
        assertEquals(0, broker.totalSuscriptoresActivos());
    }

    @Test
    void limpiaSuscriptorDesconectadoOConErrorInesperadoSinAfectarAOtrosClientes() {
        List<EmisorPrueba> emisores = new ArrayList<>();
        var broker = new BrokerLecturasSse(30_000L, 5, 0L, timeout -> {
            var emisor = new EmisorPrueba(timeout);
            emisores.add(emisor);
            return emisor;
        }, Runnable::run);

        var mot001 = new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES);
        broker.suscribir("MOT-001", () -> Optional.of(new LecturaActualMotor(mot001, null)));
        broker.suscribir("MOT-001", () -> Optional.of(new LecturaActualMotor(mot001, null)));
        broker.suscribir("MOT-001", () -> Optional.of(new LecturaActualMotor(mot001, null)));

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
        var broker = new BrokerLecturasSse(
                30_000L,
                5,
                0L,
                timeout -> {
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
            broker.suscribir("MOT-001", () -> Optional.of(new LecturaActualMotor(mot001, null)));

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
        var broker = new BrokerLecturasSse(30_000L, 1, 0L, timeout -> {
            var emisor = new EmisorPrueba(timeout);
            emisores.add(emisor);
            return emisor;
        }, Runnable::run);

        var mot001 = new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES);
        var estado = new LecturaActualMotor(mot001, null);

        broker.suscribir("MOT-001", () -> Optional.of(estado));
        assertThrows(
                BrokerLecturasSse.LimiteSuscriptoresSseException.class,
                () -> broker.suscribir("MOT-001", () -> Optional.of(estado)));

        emisores.getFirst().dispararCompletion();
        assertEquals(0, broker.suscriptoresActivos("MOT-001"));

        broker.suscribir("MOT-001", () -> Optional.of(estado));
        assertEquals(1, broker.suscriptoresActivos("MOT-001"));
    }

    @Test
    void enviaHeartbeatYLimpiaEmisoresRotos() {
        List<EmisorPrueba> emisores = new ArrayList<>();
        var broker = new BrokerLecturasSse(30_000L, 5, 0L, timeout -> {
            var emisor = new EmisorPrueba(timeout);
            emisores.add(emisor);
            return emisor;
        }, Runnable::run);

        var mot001 = new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES);
        broker.suscribir("MOT-001", () -> Optional.of(new LecturaActualMotor(mot001, null)));
        broker.suscribir("MOT-001", () -> Optional.of(new LecturaActualMotor(mot001, null)));
        emisores.get(0).falloEnSiguienteEnvio = new IOException("Conexión cerrada");

        broker.enviarHeartbeat();

        assertEquals(1, broker.suscriptoresActivos("MOT-001"));
        assertEquals(2, emisores.get(1).eventos.size());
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
        private Runnable callbackCompletion;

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
        public void complete() {
            this.completado = true;
            super.complete();
        }

        void dispararCompletion() {
            if (callbackCompletion != null) {
                callbackCompletion.run();
            }
        }
    }
}

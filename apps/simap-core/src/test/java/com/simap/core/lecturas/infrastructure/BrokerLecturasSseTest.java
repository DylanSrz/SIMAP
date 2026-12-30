package com.simap.core.lecturas.infrastructure;

import com.simap.core.lecturas.domain.EstadoMaquina;
import com.simap.core.lecturas.domain.LecturaActualMotor;
import com.simap.core.lecturas.domain.LecturaRegistrada;
import com.simap.core.lecturas.domain.LecturaSensor;
import com.simap.core.lecturas.domain.MaquinaMonitoreada;
import com.simap.core.lecturas.domain.OrigenLectura;
import com.simap.core.lecturas.domain.UmbralesMotor;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BrokerLecturasSseTest {

    private static final Instant T1 = Instant.parse("2026-12-27T18:00:00Z");

    @Test
    void enviaEventoInicialYDifundeSoloALosSuscriptoresDelMotorCorrespondiente() {
        List<EmisorPrueba> emisores = new ArrayList<>();
        var broker = new BrokerLecturasSse(30_000L, 5, 0L, timeout -> {
            var emisor = new EmisorPrueba(timeout);
            emisores.add(emisor);
            return emisor;
        });

        var mot001 = new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES);
        var mot002 = new MaquinaMonitoreada(2L, "MOT-002", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES);

        broker.suscribir(new LecturaActualMotor(mot001, null));
        broker.suscribir(new LecturaActualMotor(mot002, null));

        assertEquals(1, broker.suscriptoresActivos("MOT-001"));
        assertEquals(1, broker.suscriptoresActivos("MOT-002"));
        assertEquals(1, emisores.get(0).eventosEnviados);
        assertEquals(1, emisores.get(1).eventosEnviados);

        broker.difundir(lecturaRegistrada(1L, "MOT-001", T1));

        assertEquals(2, emisores.get(0).eventosEnviados);
        assertEquals(1, emisores.get(1).eventosEnviados);

        broker.destroy();
        assertEquals(0, broker.totalSuscriptoresActivos());
        assertTrue(emisores.get(0).completado);
        assertTrue(emisores.get(1).completado);
    }

    @Test
    void limpiaSuscriptorDesconectadoSinAfectarAOtrosClientes() {
        List<EmisorPrueba> emisores = new ArrayList<>();
        var broker = new BrokerLecturasSse(30_000L, 5, 0L, timeout -> {
            var emisor = new EmisorPrueba(timeout);
            emisores.add(emisor);
            return emisor;
        });

        var mot001 = new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES);
        broker.suscribir(new LecturaActualMotor(mot001, null));
        broker.suscribir(new LecturaActualMotor(mot001, null));

        emisores.get(0).fallarEnSiguienteEnvio = true;

        broker.difundir(lecturaRegistrada(1L, "MOT-001", T1));

        assertEquals(1, broker.suscriptoresActivos("MOT-001"));
        assertTrue(emisores.get(0).completado);
        assertEquals(2, emisores.get(1).eventosEnviados);
    }

    @Test
    void aplicaLimiteDeSuscriptoresPorMotorYLiberaAlCompletarse() {
        List<EmisorPrueba> emisores = new ArrayList<>();
        var broker = new BrokerLecturasSse(30_000L, 1, 0L, timeout -> {
            var emisor = new EmisorPrueba(timeout);
            emisores.add(emisor);
            return emisor;
        });

        var mot001 = new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES);
        var estado = new LecturaActualMotor(mot001, null);

        broker.suscribir(estado);
        assertThrows(BrokerLecturasSse.LimiteSuscriptoresSseException.class, () -> broker.suscribir(estado));

        emisores.getFirst().dispararCompletion();
        assertEquals(0, broker.suscriptoresActivos("MOT-001"));

        broker.suscribir(estado);
        assertEquals(1, broker.suscriptoresActivos("MOT-001"));
    }

    @Test
    void enviaHeartbeatYLimpiaEmisoresRotos() {
        List<EmisorPrueba> emisores = new ArrayList<>();
        var broker = new BrokerLecturasSse(30_000L, 5, 0L, timeout -> {
            var emisor = new EmisorPrueba(timeout);
            emisores.add(emisor);
            return emisor;
        });

        var mot001 = new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES);
        broker.suscribir(new LecturaActualMotor(mot001, null));
        broker.suscribir(new LecturaActualMotor(mot001, null));
        emisores.get(0).fallarEnSiguienteEnvio = true;

        broker.enviarHeartbeat();

        assertEquals(1, broker.suscriptoresActivos("MOT-001"));
        assertEquals(2, emisores.get(1).eventosEnviados);
    }

    private static LecturaRegistrada lecturaRegistrada(long maquinaId, String codigoMotor, Instant registradoEn) {
        var sensor = new LecturaSensor(
                "esp32-" + codigoMotor.toLowerCase(),
                codigoMotor,
                new BigDecimal("48.50"),
                new BigDecimal("57.20"),
                registradoEn,
                registradoEn.plusSeconds(1),
                OrigenLectura.ESP32,
                Map.of());
        return new LecturaRegistrada(maquinaId, 10L, sensor, false);
    }

    private static final class EmisorPrueba extends SseEmitter {
        int eventosEnviados = 0;
        boolean fallarEnSiguienteEnvio = false;
        boolean completado = false;
        private Runnable callbackCompletion;

        EmisorPrueba(long timeout) {
            super(timeout);
        }

        @Override
        public void send(SseEventBuilder builder) throws IOException {
            if (fallarEnSiguienteEnvio) {
                throw new IOException("Conexión cerrada por el cliente");
            }
            eventosEnviados++;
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

package com.simap.core.lecturas.application;

import com.simap.core.lecturas.domain.ConsultaLecturasHistoricas;
import com.simap.core.lecturas.domain.EstadoMaquina;
import com.simap.core.lecturas.domain.LecturaRegistrada;
import com.simap.core.lecturas.domain.LecturaSensor;
import com.simap.core.lecturas.domain.MaquinaMonitoreada;
import com.simap.core.lecturas.domain.OrdenLecturas;
import com.simap.core.lecturas.domain.OrigenLectura;
import com.simap.core.lecturas.domain.PaginaLecturas;
import com.simap.core.lecturas.domain.UmbralesMotor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConsultarLecturasMotorServicioTest {

    private static final Instant T1 = Instant.parse("2026-12-27T10:00:00Z");
    private static final Instant T2 = Instant.parse("2026-12-27T11:00:00Z");
    private static final Instant T3 = Instant.parse("2026-12-27T12:00:00Z");

    private MaquinasMemoria maquinas;
    private ConsultasMemoria consultas;
    private ConsultarLecturasMotor servicio;

    @BeforeEach
    void preparar() {
        maquinas = new MaquinasMemoria();
        consultas = new ConsultasMemoria();
        servicio = new ConsultarLecturasMotorServicio(maquinas, consultas);
    }

    @Test
    void consultaHistoricoPaginadoPorRangoYOrdenParaMaquinaExistente() {
        maquinas.registrar(new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES));
        maquinas.registrar(new MaquinaMonitoreada(2L, "MOT-002", EstadoMaquina.ACTIVA, UmbralesMotor.SIN_UMBRALES));

        consultas.agregar(lectura(1L, "MOT-001", "30.00", T1));
        consultas.agregar(lectura(1L, "MOT-001", "40.00", T2));
        consultas.agregar(lectura(1L, "MOT-001", "50.00", T3));
        consultas.agregar(lectura(2L, "MOT-002", "99.00", T2));

        var consulta = new ConsultaLecturasHistoricas("MOT-001", T1, T3, 0, 2, OrdenLecturas.ASC);
        var resultado = servicio.consultarHistorico(consulta);

        assertTrue(resultado.isPresent());
        var pagina = resultado.get();
        assertEquals(3L, pagina.totalElementos());
        assertEquals(2L, pagina.totalPaginas());
        assertTrue(pagina.tieneSiguiente());
        assertFalse(pagina.tieneAnterior());
        assertEquals(2, pagina.elementos().size());
        assertEquals(T1, pagina.elementos().get(0).lectura().registradoEn());
        assertEquals(T2, pagina.elementos().get(1).lectura().registradoEn());
    }

    @Test
    void permiteConsultarHistoricoDeMaquinaFueraDeServicio() {
        maquinas.registrar(new MaquinaMonitoreada(1L, "MOT-BAJA", EstadoMaquina.FUERA_DE_SERVICIO, UmbralesMotor.SIN_UMBRALES));
        consultas.agregar(lectura(1L, "MOT-BAJA", "65.00", T1));

        var consulta = ConsultaLecturasHistoricas.conValoresPorDefecto("MOT-BAJA", null, null, null, null, null);
        var resultado = servicio.consultarHistorico(consulta);

        assertTrue(resultado.isPresent());
        assertEquals(1L, resultado.get().totalElementos());
    }

    @Test
    void devuelveVacioCuandoLaMaquinaNoExisteEnHistoricoOActual() {
        var consulta = ConsultaLecturasHistoricas.conValoresPorDefecto("MOT-404", null, null, null, null, null);

        assertTrue(servicio.consultarHistorico(consulta).isEmpty());
        assertTrue(servicio.consultarActual("MOT-404").isEmpty());
    }

    @Test
    void consultaLecturaActualCuandoElMotorTieneLecturasYCuandoAunNoTiene() {
        var umbrales = new UmbralesMotor(new BigDecimal("70.00"), new BigDecimal("85.00"), new BigDecimal("75.00"));
        maquinas.registrar(new MaquinaMonitoreada(1L, "MOT-001", EstadoMaquina.ACTIVA, umbrales));

        var sinLecturas = servicio.consultarActual("  MOT-001 ");
        assertTrue(sinLecturas.isPresent());
        assertFalse(sinLecturas.get().tieneLectura());
        assertNull(sinLecturas.get().ultimaLectura());
        assertEquals(umbrales, sinLecturas.get().maquina().umbrales());

        consultas.agregar(lectura(1L, "MOT-001", "45.00", T1));
        consultas.agregar(lectura(1L, "MOT-001", "72.00", T3));
        consultas.agregar(lectura(1L, "MOT-001", "55.00", T2));

        var conLecturas = servicio.consultarActual("MOT-001");
        assertTrue(conLecturas.isPresent());
        assertTrue(conLecturas.get().tieneLectura());
        assertEquals(T3, conLecturas.get().ultimaLectura().lectura().registradoEn());
        assertEquals(new BigDecimal("72.00"), conLecturas.get().ultimaLectura().lectura().temperaturaC());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void rechazaCodigoInternoInvalidoEnConsultaActual(String codigo) {
        assertThrows(IllegalArgumentException.class, () -> servicio.consultarActual(codigo));
    }

    @Test
    void rechazaDependenciasOConsultaNula() {
        assertThrows(IllegalArgumentException.class, () -> new ConsultarLecturasMotorServicio(null, consultas));
        assertThrows(IllegalArgumentException.class, () -> new ConsultarLecturasMotorServicio(maquinas, null));
        assertThrows(IllegalArgumentException.class, () -> servicio.consultarHistorico(null));
    }

    private static LecturaRegistrada lectura(long maquinaId, String codigoMotor, String tempC, Instant registradoEn) {
        var sensor = new LecturaSensor(
                "esp32-" + codigoMotor.toLowerCase(),
                codigoMotor,
                new BigDecimal(tempC),
                new BigDecimal("55.00"),
                registradoEn,
                registradoEn.plusSeconds(1),
                OrigenLectura.ESP32,
                Map.of());
        return new LecturaRegistrada(maquinaId, 10L, sensor, false);
    }

    private static final class MaquinasMemoria implements RepositorioMaquinasLectura {
        private final Map<String, MaquinaMonitoreada> porCodigo = new HashMap<>();

        void registrar(MaquinaMonitoreada maquina) {
            porCodigo.put(maquina.codigoInterno(), maquina);
        }

        @Override
        public Optional<MaquinaMonitoreada> buscarPorCodigoInterno(String codigoInterno) {
            return Optional.ofNullable(porCodigo.get(codigoInterno));
        }

        @Override
        public Optional<MaquinaMonitoreada> actualizarUmbrales(String codigoInterno, UmbralesMotor umbrales) {
            return Optional.empty();
        }
    }

    private static final class ConsultasMemoria implements RepositorioConsultasLecturas {
        private final List<LecturaRegistrada> almacen = new ArrayList<>();

        void agregar(LecturaRegistrada lectura) {
            almacen.add(lectura);
        }

        @Override
        public PaginaLecturas buscarPorMaquinaYRango(long maquinaId, ConsultaLecturasHistoricas consulta) {
            Comparator<LecturaRegistrada> comparador = Comparator.comparing(l -> l.lectura().registradoEn());
            if (consulta.orden() == OrdenLecturas.DESC) {
                comparador = comparador.reversed();
            }
            List<LecturaRegistrada> filtradas = almacen.stream()
                    .filter(l -> l.maquinaId() == maquinaId)
                    .filter(l -> consulta.desde() == null || !l.lectura().registradoEn().isBefore(consulta.desde()))
                    .filter(l -> consulta.hasta() == null || !l.lectura().registradoEn().isAfter(consulta.hasta()))
                    .sorted(comparador)
                    .toList();
            int desdeIdx = (int) Math.min(consulta.offset(), filtradas.size());
            int hastaIdx = Math.min(desdeIdx + consulta.tamano(), filtradas.size());
            return new PaginaLecturas(
                    filtradas.subList(desdeIdx, hastaIdx),
                    consulta.pagina(),
                    consulta.tamano(),
                    filtradas.size());
        }

        @Override
        public Optional<LecturaRegistrada> buscarUltimaPorMaquina(long maquinaId) {
            return almacen.stream()
                    .filter(l -> l.maquinaId() == maquinaId)
                    .max(Comparator.comparing(l -> l.lectura().registradoEn()));
        }
    }
}

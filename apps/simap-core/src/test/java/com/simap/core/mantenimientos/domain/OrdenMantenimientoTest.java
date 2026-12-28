package com.simap.core.mantenimientos.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrdenMantenimientoTest {

    private static final Instant T0 = Instant.parse("2026-12-22T08:00:00Z");
    private static final Instant T1 = Instant.parse("2026-12-22T09:00:00Z");
    private static final Instant T2 = Instant.parse("2026-12-22T10:00:00Z");
    private static final Instant T3 = Instant.parse("2026-12-22T11:30:00Z");
    private static final Instant T4 = Instant.parse("2026-12-22T12:00:00Z");
    private static final Instant T5 = Instant.parse("2026-12-22T13:00:00Z");
    private static final Instant T6 = Instant.parse("2026-12-22T14:00:00Z");
    private static final Instant T7 = Instant.parse("2026-12-22T15:00:00Z");

    private static final Long MAQUINA_ID = 10L;
    private static final Long COMPONENTE_ID = 20L;
    private static final Long SUPERVISOR_ID = 1L;
    private static final Long TECNICO_ID = 2L;

    @Test
    void flujoCompletoPreventivaHastaAprobadaSinCausaNiAdjuntos() {
        OrdenMantenimiento orden = crearOrden(TipoOrden.PREVENTIVA, false, List.of(
                ActividadOrden.pendiente(1L, "Inspeccionar rodamientos", 1),
                ActividadOrden.pendiente(2L, "Engrasar eje", 2)));

        assertEquals(EstadoOrden.PROGRAMADA, orden.estado());
        assertFalse(orden.requiereMaquinaEnMantenimiento());
        assertEquals(1, orden.historial().size());

        orden.asignar(SUPERVISOR_ID, TECNICO_ID, T1);
        assertEquals(EstadoOrden.ASIGNADA, orden.estado());
        assertEquals(SUPERVISOR_ID, orden.supervisorId());
        assertEquals(TECNICO_ID, orden.tecnicoAsignadoId());
        assertFalse(orden.requiereMaquinaEnMantenimiento());

        orden.iniciarEjecucion(TECNICO_ID, T2);
        assertEquals(EstadoOrden.EN_EJECUCION, orden.estado());
        assertEquals(T2, orden.fechaInicioReal());
        assertFalse(orden.requiereMaquinaEnMantenimiento());

        orden.completarActividad(1, T2.plusSeconds(1800));
        orden.completarActividad(2, T3.minusSeconds(300));

        orden.finalizar(TECNICO_ID, informeValidoPreventiva(), T3);
        assertEquals(EstadoOrden.FINALIZADA, orden.estado());
        assertEquals(90, orden.tiempoRealMinutos());
        assertEquals(T3, orden.fechaFinReal());
        assertTrue(orden.sinRepuestos());
        assertTrue(orden.sinServiciosExternos());
        assertNull(orden.causaFallaId());
        assertNull(orden.causaFallaDetalle());
        assertTrue(orden.adjuntos().isEmpty());

        orden.aprobar(SUPERVISOR_ID, T4);
        assertEquals(EstadoOrden.APROBADA, orden.estado());
        assertFalse(orden.requiereMaquinaEnMantenimiento());
        assertEquals(5, orden.historial().size());
        assertEquals(
                List.of(
                        EstadoOrden.PROGRAMADA,
                        EstadoOrden.ASIGNADA,
                        EstadoOrden.EN_EJECUCION,
                        EstadoOrden.FINALIZADA,
                        EstadoOrden.APROBADA),
                orden.historial().stream().map(CambioEstadoOrden::estadoNuevo).toList());
    }

    @Test
    void flujoCompletoCorrectivaConRechazoReejecucionYAprobacion() {
        OrdenMantenimiento orden = crearOrden(TipoOrden.CORRECTIVA, false, List.of(
                ActividadOrden.pendiente(null, "Reemplazar rodamiento dañado", 1)));

        orden.asignar(SUPERVISOR_ID, TECNICO_ID, T1);
        orden.iniciarEjecucion(TECNICO_ID, T2);
        assertTrue(orden.requiereMaquinaEnMantenimiento());

        orden.completarActividad(1, T2.plusSeconds(600));
        RepuestoOrden rodamiento = new RepuestoOrden(5L, "Rodamiento 6205", new BigDecimal("2"), "UND", null);
        ServicioExternoOrden alineacion = new ServicioExternoOrden("Taller Norte", "Alineación láser", LocalDate.of(2026, 12, 22), null);
        InformeCierre informeConEvidencia = new InformeCierre(
                120,
                T3,
                7L,
                "Desgaste por falta de lubricación",
                List.of(rodamiento),
                false,
                List.of(alineacion),
                false,
                "Se verificó vibración normal",
                List.of("s3://simap/adjuntos/foto-1.jpg"));

        orden.finalizar(TECNICO_ID, informeConEvidencia, T3);
        assertTrue(orden.requiereMaquinaEnMantenimiento());
        assertEquals(List.of("s3://simap/adjuntos/foto-1.jpg"), orden.adjuntos());

        orden.rechazar(SUPERVISOR_ID, "  Falta registrar la medición de temperatura final  ", T4);
        assertEquals(EstadoOrden.RECHAZADA, orden.estado());
        assertEquals("Falta registrar la medición de temperatura final", orden.motivoRechazo());
        assertTrue(orden.requiereMaquinaEnMantenimiento());

        orden.iniciarEjecucion(TECNICO_ID, T5);
        assertEquals(EstadoOrden.EN_EJECUCION, orden.estado());
        assertEquals(T2, orden.fechaInicioReal());
        assertTrue(orden.requiereMaquinaEnMantenimiento());

        orden.finalizar(TECNICO_ID, new InformeCierre(
                140,
                T6,
                null,
                "Desgaste por falta de lubricación (verificado en caliente)",
                List.of(rodamiento),
                false,
                List.of(),
                true,
                "Temperatura estabilizada en 52 °C",
                null), T6);
        orden.aprobar(SUPERVISOR_ID, T7);

        assertEquals(EstadoOrden.APROBADA, orden.estado());
        assertFalse(orden.requiereMaquinaEnMantenimiento());
        assertEquals(8, orden.historial().size());
        assertEquals("Falta registrar la medición de temperatura final", orden.historial().get(4).motivo());
    }

    @Test
    void rechazaProgramacionConCamposInvalidosYPermitePreventivaAutomaticaSinCreador() {
        List<ActividadOrden> acts = List.of(ActividadOrden.pendiente(null, "Revisar", 1));

        assertThrows(IllegalArgumentException.class, () -> OrdenMantenimiento.programar(
                1L, null, null, TipoOrden.PREVENTIVA, PrioridadOrden.MEDIA, false, "Título", "Desc", T1, SUPERVISOR_ID, acts, T0));
        assertThrows(IllegalArgumentException.class, () -> OrdenMantenimiento.programar(
                1L, MAQUINA_ID, null, null, PrioridadOrden.MEDIA, false, "Título", "Desc", T1, SUPERVISOR_ID, acts, T0));
        assertThrows(IllegalArgumentException.class, () -> OrdenMantenimiento.programar(
                1L, MAQUINA_ID, null, TipoOrden.PREVENTIVA, null, false, "Título", "Desc", T1, SUPERVISOR_ID, acts, T0));
        assertThrows(IllegalArgumentException.class, () -> OrdenMantenimiento.programar(
                1L, MAQUINA_ID, null, TipoOrden.PREVENTIVA, PrioridadOrden.MEDIA, false, "   ", "Desc", T1, SUPERVISOR_ID, acts, T0));
        assertThrows(IllegalArgumentException.class, () -> OrdenMantenimiento.programar(
                1L, MAQUINA_ID, null, TipoOrden.PREVENTIVA, PrioridadOrden.MEDIA, false, "Título", "", T1, SUPERVISOR_ID, acts, T0));
        assertThrows(IllegalArgumentException.class, () -> OrdenMantenimiento.programar(
                1L, MAQUINA_ID, null, TipoOrden.PREVENTIVA, PrioridadOrden.MEDIA, false, "Título", "Desc", null, SUPERVISOR_ID, acts, T0));
        assertThrows(IllegalArgumentException.class, () -> OrdenMantenimiento.programar(
                1L, MAQUINA_ID, null, TipoOrden.PREVENTIVA, PrioridadOrden.MEDIA, false, "Título", "Desc", T1, null, acts, T0));
        assertThrows(IllegalArgumentException.class, () -> OrdenMantenimiento.programar(
                1L, MAQUINA_ID, null, TipoOrden.PREVENTIVA, PrioridadOrden.MEDIA, false, "Título", "Desc", T1, SUPERVISOR_ID, acts, null));
        assertThrows(IllegalArgumentException.class, () -> OrdenMantenimiento.programar(
                1L, MAQUINA_ID, null, TipoOrden.CORRECTIVA, PrioridadOrden.MEDIA, true, "Título", "Desc", T1, null, acts, T0));

        OrdenMantenimiento automatica = crearOrden(TipoOrden.PREVENTIVA, true, acts);
        assertTrue(automatica.generadaAutomaticamente());
        assertNull(automatica.creadoPor());
    }

    @Test
    void rechazaTransicionesInvalidasEnCadaEstado() {
        List<ActividadOrden> acts = List.of(ActividadOrden.pendiente(null, "Revisar", 1));
        InformeCierre informe = informeValidoPreventiva();

        OrdenMantenimiento programada = crearOrden(TipoOrden.PREVENTIVA, false, acts);
        assertTransicionInvalida(EstadoOrden.PROGRAMADA, EstadoOrden.EN_EJECUCION,
                () -> programada.iniciarEjecucion(TECNICO_ID, T1));
        assertTransicionInvalida(EstadoOrden.PROGRAMADA, EstadoOrden.FINALIZADA,
                () -> programada.finalizar(TECNICO_ID, informe, T1));
        assertTransicionInvalida(EstadoOrden.PROGRAMADA, EstadoOrden.APROBADA,
                () -> programada.aprobar(SUPERVISOR_ID, T1));
        assertTransicionInvalida(EstadoOrden.PROGRAMADA, EstadoOrden.RECHAZADA,
                () -> programada.rechazar(SUPERVISOR_ID, "Motivo", T1));

        OrdenMantenimiento asignada = crearOrden(TipoOrden.PREVENTIVA, false, acts);
        asignada.asignar(SUPERVISOR_ID, TECNICO_ID, T1);
        assertTransicionInvalida(EstadoOrden.ASIGNADA, EstadoOrden.ASIGNADA,
                () -> asignada.asignar(SUPERVISOR_ID, TECNICO_ID, T2));
        assertTransicionInvalida(EstadoOrden.ASIGNADA, EstadoOrden.FINALIZADA,
                () -> asignada.finalizar(TECNICO_ID, informe, T2));
        assertTransicionInvalida(EstadoOrden.ASIGNADA, EstadoOrden.APROBADA,
                () -> asignada.aprobar(SUPERVISOR_ID, T2));
        assertTransicionInvalida(EstadoOrden.ASIGNADA, EstadoOrden.RECHAZADA,
                () -> asignada.rechazar(SUPERVISOR_ID, "Motivo", T2));

        OrdenMantenimiento enEjecucion = crearOrden(TipoOrden.PREVENTIVA, false, acts);
        enEjecucion.asignar(SUPERVISOR_ID, TECNICO_ID, T1);
        enEjecucion.iniciarEjecucion(TECNICO_ID, T2);
        assertTransicionInvalida(EstadoOrden.EN_EJECUCION, EstadoOrden.ASIGNADA,
                () -> enEjecucion.asignar(SUPERVISOR_ID, TECNICO_ID, T3));
        assertTransicionInvalida(EstadoOrden.EN_EJECUCION, EstadoOrden.EN_EJECUCION,
                () -> enEjecucion.iniciarEjecucion(TECNICO_ID, T3));
        assertTransicionInvalida(EstadoOrden.EN_EJECUCION, EstadoOrden.APROBADA,
                () -> enEjecucion.aprobar(SUPERVISOR_ID, T3));
        assertTransicionInvalida(EstadoOrden.EN_EJECUCION, EstadoOrden.RECHAZADA,
                () -> enEjecucion.rechazar(SUPERVISOR_ID, "Motivo", T3));

        OrdenMantenimiento finalizada = crearOrden(TipoOrden.PREVENTIVA, false, acts);
        finalizada.asignar(SUPERVISOR_ID, TECNICO_ID, T1);
        finalizada.iniciarEjecucion(TECNICO_ID, T2);
        finalizada.completarActividad(1, T2.plusSeconds(300));
        finalizada.finalizar(TECNICO_ID, informe, T3);
        assertTransicionInvalida(EstadoOrden.FINALIZADA, EstadoOrden.ASIGNADA,
                () -> finalizada.asignar(SUPERVISOR_ID, TECNICO_ID, T4));
        assertTransicionInvalida(EstadoOrden.FINALIZADA, EstadoOrden.EN_EJECUCION,
                () -> finalizada.iniciarEjecucion(TECNICO_ID, T4));
        assertTransicionInvalida(EstadoOrden.FINALIZADA, EstadoOrden.FINALIZADA,
                () -> finalizada.finalizar(TECNICO_ID, informe, T4));

        OrdenMantenimiento rechazada = crearOrden(TipoOrden.PREVENTIVA, false, acts);
        rechazada.asignar(SUPERVISOR_ID, TECNICO_ID, T1);
        rechazada.iniciarEjecucion(TECNICO_ID, T2);
        rechazada.completarActividad(1, T2.plusSeconds(300));
        rechazada.finalizar(TECNICO_ID, informe, T3);
        rechazada.rechazar(SUPERVISOR_ID, "Motivo válido", T4);
        assertTransicionInvalida(EstadoOrden.RECHAZADA, EstadoOrden.ASIGNADA,
                () -> rechazada.asignar(SUPERVISOR_ID, TECNICO_ID, T5));
        assertTransicionInvalida(EstadoOrden.RECHAZADA, EstadoOrden.FINALIZADA,
                () -> rechazada.finalizar(TECNICO_ID, informe, T5));
        assertTransicionInvalida(EstadoOrden.RECHAZADA, EstadoOrden.APROBADA,
                () -> rechazada.aprobar(SUPERVISOR_ID, T5));
        assertTransicionInvalida(EstadoOrden.RECHAZADA, EstadoOrden.RECHAZADA,
                () -> rechazada.rechazar(SUPERVISOR_ID, "Otro", T5));

        OrdenMantenimiento aprobada = crearOrden(TipoOrden.PREVENTIVA, false, acts);
        aprobada.asignar(SUPERVISOR_ID, TECNICO_ID, T1);
        aprobada.iniciarEjecucion(TECNICO_ID, T2);
        aprobada.completarActividad(1, T2.plusSeconds(300));
        aprobada.finalizar(TECNICO_ID, informe, T3);
        aprobada.aprobar(SUPERVISOR_ID, T4);
        assertTransicionInvalida(EstadoOrden.APROBADA, EstadoOrden.ASIGNADA,
                () -> aprobada.asignar(SUPERVISOR_ID, TECNICO_ID, T5));
        assertTransicionInvalida(EstadoOrden.APROBADA, EstadoOrden.EN_EJECUCION,
                () -> aprobada.iniciarEjecucion(TECNICO_ID, T5));
        assertTransicionInvalida(EstadoOrden.APROBADA, EstadoOrden.FINALIZADA,
                () -> aprobada.finalizar(TECNICO_ID, informe, T5));
        assertTransicionInvalida(EstadoOrden.APROBADA, EstadoOrden.APROBADA,
                () -> aprobada.aprobar(SUPERVISOR_ID, T5));
        assertTransicionInvalida(EstadoOrden.APROBADA, EstadoOrden.RECHAZADA,
                () -> aprobada.rechazar(SUPERVISOR_ID, "Motivo", T5));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void rechazoSinMotivoFallaYSinMutarEstado(String motivo) {
        OrdenMantenimiento orden = crearOrden(TipoOrden.PREVENTIVA, false, List.of(
                ActividadOrden.pendiente(null, "Revisar", 1)));
        orden.asignar(SUPERVISOR_ID, TECNICO_ID, T1);
        orden.iniciarEjecucion(TECNICO_ID, T2);
        orden.completarActividad(1, T2.plusSeconds(300));
        orden.finalizar(TECNICO_ID, informeValidoPreventiva(), T3);

        assertThrows(IllegalArgumentException.class, () -> orden.rechazar(SUPERVISOR_ID, motivo, T4));
        assertEquals(EstadoOrden.FINALIZADA, orden.estado());
        assertNull(orden.motivoRechazo());
        assertEquals(4, orden.historial().size());
    }

    @Test
    void cierreExigeActividadesRegistradasYCompletadas() {
        OrdenMantenimiento sinActividades = crearOrden(TipoOrden.PREVENTIVA, false, List.of());
        sinActividades.asignar(SUPERVISOR_ID, TECNICO_ID, T1);
        sinActividades.iniciarEjecucion(TECNICO_ID, T2);

        CierreOrdenInvalidoException exVacia = assertThrows(
                CierreOrdenInvalidoException.class,
                () -> sinActividades.finalizar(TECNICO_ID, informeValidoPreventiva(), T3));
        assertEquals(1, exVacia.incumplimientos().size());
        assertEquals(EstadoOrden.EN_EJECUCION, sinActividades.estado());
        assertEquals(3, sinActividades.historial().size());

        OrdenMantenimiento conPendiente = crearOrden(TipoOrden.PREVENTIVA, false, List.of(
                ActividadOrden.pendiente(null, "Paso 1", 1),
                ActividadOrden.pendiente(null, "Paso 2", 2)));
        conPendiente.asignar(SUPERVISOR_ID, TECNICO_ID, T1);
        conPendiente.iniciarEjecucion(TECNICO_ID, T2);
        conPendiente.completarActividad(1, T2.plusSeconds(120));

        CierreOrdenInvalidoException exIncompleta = assertThrows(
                CierreOrdenInvalidoException.class,
                () -> conPendiente.finalizar(TECNICO_ID, informeValidoPreventiva(), T3));
        assertEquals(1, exIncompleta.incumplimientos().size());
        assertEquals(EstadoOrden.EN_EJECUCION, conPendiente.estado());
    }

    @Test
    void cierreExigeTiempoRealPositivoYFechaFinNoAnteriorAInicio() {
        for (Integer tiempo : new Integer[]{null, 0, -15}) {
            OrdenMantenimiento orden = crearOrdenEnEjecucionConActividadLista(TipoOrden.PREVENTIVA);
            InformeCierre informe = new InformeCierre(
                    tiempo, T3, null, null, List.of(), true, List.of(), true, null, List.of());

            assertThrows(CierreOrdenInvalidoException.class, () -> orden.finalizar(TECNICO_ID, informe, T3));
            assertEquals(EstadoOrden.EN_EJECUCION, orden.estado());
        }

        OrdenMantenimiento orden = crearOrdenEnEjecucionConActividadLista(TipoOrden.PREVENTIVA);
        InformeCierre fechaInvalida = new InformeCierre(
                30, T2.minusSeconds(1), null, null, List.of(), true, List.of(), true, null, List.of());
        assertThrows(CierreOrdenInvalidoException.class, () -> orden.finalizar(TECNICO_ID, fechaInvalida, T3));
        assertEquals(EstadoOrden.EN_EJECUCION, orden.estado());
    }

    @Test
    void cierreExigeRepuestosYServiciosExternosSinContradicciones() {
        RepuestoOrden repuesto = new RepuestoOrden(null, "Filtro", BigDecimal.ONE, "UND", null);
        ServicioExternoOrden servicio = new ServicioExternoOrden("Proveedor SA", "Balanceo", null, null);

        OrdenMantenimiento sinMarcarRepuestos = crearOrdenEnEjecucionConActividadLista(TipoOrden.PREVENTIVA);
        assertThrows(CierreOrdenInvalidoException.class, () -> sinMarcarRepuestos.finalizar(
                TECNICO_ID, new InformeCierre(45, T3, null, null, List.of(), false, List.of(), true, null, List.of()), T3));

        OrdenMantenimiento repuestosContradictorios = crearOrdenEnEjecucionConActividadLista(TipoOrden.PREVENTIVA);
        assertThrows(CierreOrdenInvalidoException.class, () -> repuestosContradictorios.finalizar(
                TECNICO_ID, new InformeCierre(45, T3, null, null, List.of(repuesto), true, List.of(), true, null, List.of()), T3));

        OrdenMantenimiento sinMarcarServicios = crearOrdenEnEjecucionConActividadLista(TipoOrden.PREVENTIVA);
        assertThrows(CierreOrdenInvalidoException.class, () -> sinMarcarServicios.finalizar(
                TECNICO_ID, new InformeCierre(45, T3, null, null, List.of(), true, List.of(), false, null, List.of()), T3));

        OrdenMantenimiento serviciosContradictorios = crearOrdenEnEjecucionConActividadLista(TipoOrden.PREVENTIVA);
        assertThrows(CierreOrdenInvalidoException.class, () -> serviciosContradictorios.finalizar(
                TECNICO_ID, new InformeCierre(45, T3, null, null, List.of(), true, List.of(servicio), true, null, List.of()), T3));
    }

    @Test
    void correctivaExigeCausaDeFallaPorIdODetalle() {
        OrdenMantenimiento sinCausa = crearOrdenEnEjecucionConActividadLista(TipoOrden.CORRECTIVA);
        CierreOrdenInvalidoException ex = assertThrows(
                CierreOrdenInvalidoException.class,
                () -> sinCausa.finalizar(
                        TECNICO_ID, new InformeCierre(60, T3, null, "   ", List.of(), true, List.of(), true, null, List.of()), T3));
        assertEquals(1, ex.incumplimientos().size());
        assertEquals(EstadoOrden.EN_EJECUCION, sinCausa.estado());

        OrdenMantenimiento conId = crearOrdenEnEjecucionConActividadLista(TipoOrden.CORRECTIVA);
        conId.finalizar(TECNICO_ID, new InformeCierre(60, T3, 3L, null, List.of(), true, List.of(), true, null, List.of()), T3);
        assertEquals(EstadoOrden.FINALIZADA, conId.estado());
        assertEquals(3L, conId.causaFallaId());

        OrdenMantenimiento conDetalle = crearOrdenEnEjecucionConActividadLista(TipoOrden.CORRECTIVA);
        conDetalle.finalizar(TECNICO_ID, new InformeCierre(60, T3, null, "Sobrecalentamiento", List.of(), true, List.of(), true, null, List.of()), T3);
        assertEquals(EstadoOrden.FINALIZADA, conDetalle.estado());
        assertEquals("Sobrecalentamiento", conDetalle.causaFallaDetalle());
    }

    @Test
    void completarActividadValidaEstadoYSecuencia() {
        OrdenMantenimiento programada = crearOrden(TipoOrden.PREVENTIVA, false, List.of(
                ActividadOrden.pendiente(null, "Inspección", 1)));
        assertThrows(IllegalStateException.class, () -> programada.completarActividad(1, T1));

        programada.asignar(SUPERVISOR_ID, TECNICO_ID, T1);
        programada.iniciarEjecucion(TECNICO_ID, T2);
        assertThrows(IllegalArgumentException.class, () -> programada.completarActividad(99, T2));
    }

    @Test
    void validaInvariantesDeObjetosDeValorDelDominio() {
        assertThrows(IllegalArgumentException.class, () -> new ActividadOrden(null, " ", 1, false, null));
        assertThrows(IllegalArgumentException.class, () -> new ActividadOrden(null, "Revisar", 0, false, null));
        assertThrows(IllegalArgumentException.class, () -> new ActividadOrden(null, "Revisar", 1, false, T1));
        assertThrows(IllegalArgumentException.class, () -> ActividadOrden.pendiente(null, "Revisar", 1).completar(null));

        assertThrows(IllegalArgumentException.class, () -> new RepuestoOrden(null, " ", BigDecimal.ONE, "UND", null));
        assertThrows(IllegalArgumentException.class, () -> new RepuestoOrden(null, "Sello", BigDecimal.ZERO, "UND", null));
        assertThrows(IllegalArgumentException.class, () -> new RepuestoOrden(null, "Sello", new BigDecimal("-1"), "UND", null));

        assertThrows(IllegalArgumentException.class, () -> new ServicioExternoOrden(" ", "Calibración", null, null));
        assertThrows(IllegalArgumentException.class, () -> new ServicioExternoOrden("Proveedor", "", null, null));

        assertThrows(IllegalArgumentException.class, () -> new CambioEstadoOrden(null, null, 1L, null, T0));
        assertThrows(IllegalArgumentException.class, () -> new CambioEstadoOrden(null, EstadoOrden.PROGRAMADA, 1L, null, null));
        assertThrows(IllegalArgumentException.class, () -> new CambioEstadoOrden(EstadoOrden.FINALIZADA, EstadoOrden.RECHAZADA, 1L, " ", T0));
    }

    @Test
    void permiteAgregarActividadesAOrdenCreadaSinEllasYLlevarlaHastaFinalizada() {
        OrdenMantenimiento orden = crearOrden(TipoOrden.CORRECTIVA, false, List.of());

        orden.agregarActividad(ActividadOrden.pendiente(null, "Inspeccionar carcasa", 1));
        orden.asignar(SUPERVISOR_ID, TECNICO_ID, T1);
        orden.agregarActividad(ActividadOrden.pendiente(null, "Verificar aislamiento", 2));
        orden.iniciarEjecucion(TECNICO_ID, T2);
        orden.agregarActividad(ActividadOrden.pendiente(null, "Ajustar bornes", 3));

        orden.completarActividad(1, T2.plusSeconds(300));
        orden.completarActividad(2, T2.plusSeconds(600));
        orden.completarActividad(3, T2.plusSeconds(900));

        InformeCierre cierreCorrectiva = new InformeCierre(
                60, T3, 4L, null, List.of(), true, List.of(), true, "Corregido", List.of());
        orden.finalizar(TECNICO_ID, cierreCorrectiva, T3);
        assertEquals(EstadoOrden.FINALIZADA, orden.estado());
        assertEquals(3, orden.actividades().size());

        assertThrows(IllegalStateException.class,
                () -> orden.agregarActividad(ActividadOrden.pendiente(null, "Extra en finalizada", 4)));

        orden.rechazar(SUPERVISOR_ID, "Falta reapriete final", T4);
        assertThrows(IllegalStateException.class,
                () -> orden.agregarActividad(ActividadOrden.pendiente(null, "Extra en rechazada", 4)));

        orden.iniciarEjecucion(TECNICO_ID, T5);
        orden.agregarActividad(ActividadOrden.pendiente(null, "Reapriete final", 4));
        orden.completarActividad(4, T5.plusSeconds(300));
        orden.finalizar(TECNICO_ID, cierreCorrectiva, T6);
        orden.aprobar(SUPERVISOR_ID, T7);

        assertEquals(EstadoOrden.APROBADA, orden.estado());
        assertEquals(4, orden.actividades().size());
        assertThrows(IllegalStateException.class,
                () -> orden.agregarActividad(ActividadOrden.pendiente(null, "Extra en aprobada", 5)));
    }

    @Test
    void rechazaActividadesConSecuenciasDuplicadasAlProgramarYAlAgregar() {
        List<ActividadOrden> duplicadas = List.of(
                ActividadOrden.pendiente(null, "Inspeccionar el motor", 1),
                ActividadOrden.pendiente(null, "Lubricar los rodamientos", 1));
        assertThrows(IllegalArgumentException.class, () -> crearOrden(TipoOrden.PREVENTIVA, false, duplicadas));

        List<ActividadOrden> conNulo = java.util.Arrays.asList(
                ActividadOrden.pendiente(null, "Paso válido", 1),
                null);
        assertThrows(IllegalArgumentException.class, () -> crearOrden(TipoOrden.PREVENTIVA, false, conNulo));

        OrdenMantenimiento orden = crearOrden(TipoOrden.PREVENTIVA, false, List.of(
                ActividadOrden.pendiente(null, "Paso 1", 1)));
        assertThrows(IllegalArgumentException.class,
                () -> orden.agregarActividad(ActividadOrden.pendiente(null, "Duplicado", 1)));
        assertEquals(1, orden.actividades().size());
    }

    @Test
    void cierreValidaFechaFinAlternativaCuandoInformeNoTraeFechaFinReal() {
        OrdenMantenimiento orden = crearOrdenEnEjecucionConActividadLista(TipoOrden.PREVENTIVA);
        InformeCierre informeSinFechaFin = new InformeCierre(
                45, null, null, null, List.of(), true, List.of(), true, "Cierre sin fecha explícita", List.of());

        CierreOrdenInvalidoException ex = assertThrows(
                CierreOrdenInvalidoException.class,
                () -> orden.finalizar(TECNICO_ID, informeSinFechaFin, T2.minusSeconds(60)));
        assertEquals(1, ex.incumplimientos().size());
        assertEquals(EstadoOrden.EN_EJECUCION, orden.estado());
        assertNull(orden.fechaFinReal());
        assertEquals(3, orden.historial().size());
    }

    @Test
    void reconstruyeOrdenPersistidaEnEstadoAvanzadoYPermiteContinuarCiclo() {
        List<ActividadOrden> actividades = List.of(
                new ActividadOrden(1L, "Cambiar sello", 1, true, T2.plusSeconds(600)));
        List<CambioEstadoOrden> historial = List.of(
                new CambioEstadoOrden(null, EstadoOrden.PROGRAMADA, SUPERVISOR_ID, null, T0),
                new CambioEstadoOrden(EstadoOrden.PROGRAMADA, EstadoOrden.ASIGNADA, SUPERVISOR_ID, null, T1),
                new CambioEstadoOrden(EstadoOrden.ASIGNADA, EstadoOrden.EN_EJECUCION, TECNICO_ID, null, T2),
                new CambioEstadoOrden(EstadoOrden.EN_EJECUCION, EstadoOrden.FINALIZADA, TECNICO_ID, null, T3));

        OrdenMantenimiento orden = OrdenMantenimiento.reconstruir(new OrdenMantenimiento.DatosReconstruccion(
                200L,
                MAQUINA_ID,
                COMPONENTE_ID,
                TipoOrden.CORRECTIVA,
                PrioridadOrden.CRITICA,
                EstadoOrden.FINALIZADA,
                false,
                "Fuga en sello",
                "Reparación correctiva",
                T1,
                T2,
                T3,
                90,
                SUPERVISOR_ID,
                SUPERVISOR_ID,
                TECNICO_ID,
                7L,
                "  Desgaste  ",
                true,
                true,
                "  Lista para pruebas  ",
                null,
                actividades,
                List.of(),
                List.of(),
                List.of(),
                historial));

        assertEquals(200L, orden.id());
        assertEquals(EstadoOrden.FINALIZADA, orden.estado());
        assertEquals("Desgaste", orden.causaFallaDetalle());
        assertEquals("Lista para pruebas", orden.observacionesCierre());
        assertEquals(4, orden.historial().size());
        assertTrue(orden.requiereMaquinaEnMantenimiento());

        orden.aprobar(SUPERVISOR_ID, T4);
        assertEquals(EstadoOrden.APROBADA, orden.estado());
        assertEquals(5, orden.historial().size());
        assertFalse(orden.requiereMaquinaEnMantenimiento());

        assertThrows(IllegalArgumentException.class, () -> OrdenMantenimiento.reconstruir(null));
        assertThrows(IllegalArgumentException.class, () -> OrdenMantenimiento.reconstruir(
                new OrdenMantenimiento.DatosReconstruccion(
                        201L, MAQUINA_ID, null, TipoOrden.CORRECTIVA, PrioridadOrden.ALTA, EstadoOrden.PROGRAMADA,
                        true, "Auto", "Inválida", T1, null, null, null, null, null, null,
                        null, null, false, false, null, null, List.of(), List.of(), List.of(), List.of(), List.of())));
        assertThrows(IllegalArgumentException.class, () -> OrdenMantenimiento.reconstruir(
                new OrdenMantenimiento.DatosReconstruccion(
                        202L, MAQUINA_ID, null, TipoOrden.PREVENTIVA, PrioridadOrden.MEDIA, EstadoOrden.FINALIZADA,
                        false, "Fechas malas", "Desc", T1, T3, T2, 30, SUPERVISOR_ID, SUPERVISOR_ID, TECNICO_ID,
                        null, null, true, true, null, null, List.of(), List.of(), List.of(), List.of(), List.of())));
        assertThrows(IllegalArgumentException.class, () -> OrdenMantenimiento.reconstruir(
                new OrdenMantenimiento.DatosReconstruccion(
                        203L, MAQUINA_ID, null, TipoOrden.PREVENTIVA, PrioridadOrden.MEDIA, EstadoOrden.PROGRAMADA,
                        false, "Duplicadas", "Desc", T1, null, null, null, SUPERVISOR_ID, null, null,
                        null, null, false, false, null, null,
                        List.of(ActividadOrden.pendiente(null, "A", 1), ActividadOrden.pendiente(null, "B", 1)),
                        List.of(), List.of(), List.of(), List.of())));
    }

    private static void assertTransicionInvalida(EstadoOrden origenEsperado, EstadoOrden destinoEsperado, Runnable accion) {
        TransicionEstadoInvalidaException ex = assertThrows(TransicionEstadoInvalidaException.class, accion::run);
        assertEquals(origenEsperado, ex.estadoActual());
        assertEquals(destinoEsperado, ex.estadoDestino());
    }

    private static OrdenMantenimiento crearOrden(TipoOrden tipo, boolean automatica, List<ActividadOrden> actividades) {
        return OrdenMantenimiento.programar(
                100L,
                MAQUINA_ID,
                COMPONENTE_ID,
                tipo,
                PrioridadOrden.ALTA,
                automatica,
                "Mantenimiento motor bomba 1",
                "Intervención programada según plan",
                T1,
                automatica ? null : SUPERVISOR_ID,
                actividades,
                T0);
    }

    private static OrdenMantenimiento crearOrdenEnEjecucionConActividadLista(TipoOrden tipo) {
        OrdenMantenimiento orden = crearOrden(tipo, false, List.of(
                ActividadOrden.pendiente(null, "Actividad principal", 1)));
        orden.asignar(SUPERVISOR_ID, TECNICO_ID, T1);
        orden.iniciarEjecucion(TECNICO_ID, T2);
        orden.completarActividad(1, T2.plusSeconds(300));
        return orden;
    }

    private static InformeCierre informeValidoPreventiva() {
        return new InformeCierre(
                90,
                T3,
                null,
                null,
                List.of(),
                true,
                List.of(),
                true,
                "Sin novedades",
                List.of());
    }
}

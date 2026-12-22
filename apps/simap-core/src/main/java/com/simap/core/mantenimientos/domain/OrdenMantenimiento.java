package com.simap.core.mantenimientos.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public class OrdenMantenimiento {

    private final Long id;
    private final Long maquinaId;
    private final Long componenteId;
    private final TipoOrden tipo;
    private final PrioridadOrden prioridad;
    private EstadoOrden estado;
    private final boolean generadaAutomaticamente;
    private final String titulo;
    private final String descripcion;
    private final Instant fechaProgramada;
    private Instant fechaInicioReal;
    private Instant fechaFinReal;
    private Integer tiempoRealMinutos;
    private final Long creadoPor;
    private Long supervisorId;
    private Long tecnicoAsignadoId;
    private Long causaFallaId;
    private String causaFallaDetalle;
    private boolean sinRepuestos;
    private boolean sinServiciosExternos;
    private String observacionesCierre;
    private String motivoRechazo;
    private final List<ActividadOrden> actividades;
    private List<RepuestoOrden> repuestos;
    private List<ServicioExternoOrden> serviciosExternos;
    private List<String> adjuntos;
    private final List<CambioEstadoOrden> historial;

    private OrdenMantenimiento(
            Long id,
            Long maquinaId,
            Long componenteId,
            TipoOrden tipo,
            PrioridadOrden prioridad,
            boolean generadaAutomaticamente,
            String titulo,
            String descripcion,
            Instant fechaProgramada,
            Long creadoPor,
            List<ActividadOrden> actividades,
            Instant registradoEn) {
        this.id = id;
        this.maquinaId = maquinaId;
        this.componenteId = componenteId;
        this.tipo = tipo;
        this.prioridad = prioridad;
        this.estado = EstadoOrden.PROGRAMADA;
        this.generadaAutomaticamente = generadaAutomaticamente;
        this.titulo = titulo.trim();
        this.descripcion = descripcion.trim();
        this.fechaProgramada = fechaProgramada;
        this.creadoPor = creadoPor;
        this.actividades = new ArrayList<>(actividades);
        this.repuestos = List.of();
        this.serviciosExternos = List.of();
        this.adjuntos = List.of();
        this.historial = new ArrayList<>();
        this.historial.add(new CambioEstadoOrden(null, EstadoOrden.PROGRAMADA, creadoPor, null, registradoEn));
    }

    public static OrdenMantenimiento programar(
            Long id,
            Long maquinaId,
            Long componenteId,
            TipoOrden tipo,
            PrioridadOrden prioridad,
            boolean generadaAutomaticamente,
            String titulo,
            String descripcion,
            Instant fechaProgramada,
            Long creadoPor,
            List<ActividadOrden> actividades,
            Instant registradoEn) {
        requerirNoNulo(maquinaId, "Se requiere el identificador de la máquina");
        requerirNoNulo(tipo, "Se requiere el tipo de orden (PREVENTIVA o CORRECTIVA)");
        requerirNoNulo(prioridad, "Se requiere la prioridad de la orden");
        requerirTexto(titulo, "Se requiere el título de la orden");
        requerirTexto(descripcion, "Se requiere la descripción de la orden");
        requerirNoNulo(fechaProgramada, "Se requiere la fecha programada de la orden");
        requerirNoNulo(registradoEn, "Se requiere la fecha de registro de la orden");
        if (!generadaAutomaticamente && creadoPor == null) {
            throw new IllegalArgumentException("Se requiere el usuario que crea la orden cuando no es generada automáticamente");
        }
        List<ActividadOrden> listaActividades = actividades == null ? List.of() : List.copyOf(actividades);
        return new OrdenMantenimiento(
                id,
                maquinaId,
                componenteId,
                tipo,
                prioridad,
                generadaAutomaticamente,
                titulo,
                descripcion,
                fechaProgramada,
                creadoPor,
                listaActividades,
                registradoEn);
    }

    public void asignar(Long supervisorId, Long tecnicoId, Instant en) {
        exigirTransicionA(EstadoOrden.ASIGNADA);
        requerirNoNulo(supervisorId, "Se requiere el supervisor que asigna la orden");
        requerirNoNulo(tecnicoId, "Se requiere el técnico asignado a la orden");
        requerirNoNulo(en, "Se requiere la fecha y hora de la asignación");

        this.supervisorId = supervisorId;
        this.tecnicoAsignadoId = tecnicoId;
        registrarCambioEstado(EstadoOrden.ASIGNADA, supervisorId, null, en);
    }

    public void iniciarEjecucion(Long usuarioId, Instant en) {
        exigirTransicionA(EstadoOrden.EN_EJECUCION);
        requerirNoNulo(usuarioId, "Se requiere el usuario que inicia la ejecución");
        requerirNoNulo(en, "Se requiere la fecha y hora de inicio de la ejecución");

        if (this.fechaInicioReal == null) {
            this.fechaInicioReal = en;
        }
        registrarCambioEstado(EstadoOrden.EN_EJECUCION, usuarioId, null, en);
    }

    public void completarActividad(int ordenSecuencia, Instant en) {
        if (this.estado != EstadoOrden.EN_EJECUCION) {
            throw new IllegalStateException("Solo se pueden completar actividades cuando la orden está EN_EJECUCION");
        }
        requerirNoNulo(en, "Se requiere la fecha y hora en que se completó la actividad");

        for (int i = 0; i < actividades.size(); i++) {
            ActividadOrden actual = actividades.get(i);
            if (actual.ordenSecuencia() == ordenSecuencia) {
                actividades.set(i, actual.completar(en));
                return;
            }
        }
        throw new IllegalArgumentException("No existe una actividad con secuencia " + ordenSecuencia);
    }

    public void finalizar(Long usuarioId, InformeCierre informe, Instant en) {
        exigirTransicionA(EstadoOrden.FINALIZADA);
        requerirNoNulo(usuarioId, "Se requiere el usuario que finaliza la orden");
        requerirNoNulo(informe, "Se requiere el informe de cierre para finalizar la orden");
        requerirNoNulo(en, "Se requiere la fecha y hora de finalización");

        List<String> incumplimientos = validarCierre(informe);
        if (!incumplimientos.isEmpty()) {
            throw new CierreOrdenInvalidoException(incumplimientos);
        }

        this.tiempoRealMinutos = informe.tiempoRealMinutos();
        this.fechaFinReal = informe.fechaFinReal() != null ? informe.fechaFinReal() : en;
        this.causaFallaId = informe.causaFallaId();
        this.causaFallaDetalle = informe.causaFallaDetalle() == null || informe.causaFallaDetalle().isBlank()
                ? null
                : informe.causaFallaDetalle().trim();
        this.repuestos = List.copyOf(informe.repuestos());
        this.sinRepuestos = informe.sinRepuestos();
        this.serviciosExternos = List.copyOf(informe.serviciosExternos());
        this.sinServiciosExternos = informe.sinServiciosExternos();
        this.observacionesCierre = informe.observacionesCierre() == null || informe.observacionesCierre().isBlank()
                ? null
                : informe.observacionesCierre().trim();
        this.adjuntos = List.copyOf(informe.adjuntos());
        registrarCambioEstado(EstadoOrden.FINALIZADA, usuarioId, null, en);
    }

    public void aprobar(Long supervisorId, Instant en) {
        exigirTransicionA(EstadoOrden.APROBADA);
        requerirNoNulo(supervisorId, "Se requiere el supervisor que aprueba la orden");
        requerirNoNulo(en, "Se requiere la fecha y hora de la aprobación");

        this.supervisorId = supervisorId;
        registrarCambioEstado(EstadoOrden.APROBADA, supervisorId, null, en);
    }

    public void rechazar(Long supervisorId, String motivo, Instant en) {
        exigirTransicionA(EstadoOrden.RECHAZADA);
        requerirNoNulo(supervisorId, "Se requiere el supervisor que rechaza la orden");
        requerirTexto(motivo, "El rechazo de una orden exige un motivo obligatorio");
        requerirNoNulo(en, "Se requiere la fecha y hora del rechazo");

        String motivoLimpio = motivo.trim();
        this.supervisorId = supervisorId;
        this.motivoRechazo = motivoLimpio;
        registrarCambioEstado(EstadoOrden.RECHAZADA, supervisorId, motivoLimpio, en);
    }

    public boolean puedeTransicionarA(EstadoOrden destino) {
        return estado.puedeTransicionarA(destino);
    }

    public boolean requiereMaquinaEnMantenimiento() {
        return tipo == TipoOrden.CORRECTIVA && estado == EstadoOrden.EN_EJECUCION;
    }

    private List<String> validarCierre(InformeCierre informe) {
        List<String> incumplimientos = new ArrayList<>();

        if (actividades.isEmpty()) {
            incumplimientos.add("La orden debe tener al menos una actividad registrada");
        } else if (actividades.stream().anyMatch(actividad -> !actividad.completada())) {
            incumplimientos.add("Todas las actividades deben estar completadas");
        }

        if (informe.tiempoRealMinutos() == null || informe.tiempoRealMinutos() <= 0) {
            incumplimientos.add("El tiempo real en minutos es obligatorio y debe ser mayor que cero");
        }

        if (informe.fechaFinReal() != null && fechaInicioReal != null && informe.fechaFinReal().isBefore(fechaInicioReal)) {
            incumplimientos.add("La fecha de fin real no puede ser anterior a la fecha de inicio real");
        }

        if (informe.repuestos().isEmpty() && !informe.sinRepuestos()) {
            incumplimientos.add("Debe registrar repuestos o marcar explícitamente sin repuestos");
        } else if (!informe.repuestos().isEmpty() && informe.sinRepuestos()) {
            incumplimientos.add("No puede registrar repuestos y marcar sin repuestos al mismo tiempo");
        }

        if (informe.serviciosExternos().isEmpty() && !informe.sinServiciosExternos()) {
            incumplimientos.add("Debe registrar servicios externos o marcar explícitamente sin servicios externos");
        } else if (!informe.serviciosExternos().isEmpty() && informe.sinServiciosExternos()) {
            incumplimientos.add("No puede registrar servicios externos y marcar sin servicios externos al mismo tiempo");
        }

        if (tipo == TipoOrden.CORRECTIVA) {
            boolean tieneCausa = informe.causaFallaId() != null
                    || (informe.causaFallaDetalle() != null && !informe.causaFallaDetalle().isBlank());
            if (!tieneCausa) {
                incumplimientos.add("Una orden correctiva exige registrar la causa de la falla");
            }
        }

        return incumplimientos;
    }

    private void exigirTransicionA(EstadoOrden destino) {
        if (!estado.puedeTransicionarA(destino)) {
            throw new TransicionEstadoInvalidaException(estado, destino);
        }
    }

    private void registrarCambioEstado(EstadoOrden nuevoEstado, Long usuarioId, String motivo, Instant en) {
        EstadoOrden anterior = this.estado;
        this.estado = nuevoEstado;
        this.historial.add(new CambioEstadoOrden(anterior, nuevoEstado, usuarioId, motivo, en));
    }

    private static void requerirNoNulo(Object valor, String mensaje) {
        if (valor == null) {
            throw new IllegalArgumentException(mensaje);
        }
    }

    private static void requerirTexto(String valor, String mensaje) {
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException(mensaje);
        }
    }

    public Long id() {
        return id;
    }

    public Long maquinaId() {
        return maquinaId;
    }

    public Long componenteId() {
        return componenteId;
    }

    public TipoOrden tipo() {
        return tipo;
    }

    public PrioridadOrden prioridad() {
        return prioridad;
    }

    public EstadoOrden estado() {
        return estado;
    }

    public boolean generadaAutomaticamente() {
        return generadaAutomaticamente;
    }

    public String titulo() {
        return titulo;
    }

    public String descripcion() {
        return descripcion;
    }

    public Instant fechaProgramada() {
        return fechaProgramada;
    }

    public Instant fechaInicioReal() {
        return fechaInicioReal;
    }

    public Instant fechaFinReal() {
        return fechaFinReal;
    }

    public Integer tiempoRealMinutos() {
        return tiempoRealMinutos;
    }

    public Long creadoPor() {
        return creadoPor;
    }

    public Long supervisorId() {
        return supervisorId;
    }

    public Long tecnicoAsignadoId() {
        return tecnicoAsignadoId;
    }

    public Long causaFallaId() {
        return causaFallaId;
    }

    public String causaFallaDetalle() {
        return causaFallaDetalle;
    }

    public boolean sinRepuestos() {
        return sinRepuestos;
    }

    public boolean sinServiciosExternos() {
        return sinServiciosExternos;
    }

    public String observacionesCierre() {
        return observacionesCierre;
    }

    public String motivoRechazo() {
        return motivoRechazo;
    }

    public List<ActividadOrden> actividades() {
        return List.copyOf(actividades);
    }

    public List<RepuestoOrden> repuestos() {
        return List.copyOf(repuestos);
    }

    public List<ServicioExternoOrden> serviciosExternos() {
        return List.copyOf(serviciosExternos);
    }

    public List<String> adjuntos() {
        return List.copyOf(adjuntos);
    }

    public List<CambioEstadoOrden> historial() {
        return List.copyOf(historial);
    }
}

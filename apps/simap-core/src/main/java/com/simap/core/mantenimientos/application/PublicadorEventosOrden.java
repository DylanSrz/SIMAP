package com.simap.core.mantenimientos.application;

import com.simap.core.mantenimientos.domain.EstadoOrden;
import com.simap.core.mantenimientos.domain.TipoOrden;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public interface PublicadorEventosOrden {

    void publicarOrdenAsignada(EventoOrdenAsignada evento);

    void publicarEstadoCambiado(EventoEstadoCambiado evento);

    void publicarMantenimientoProximo(EventoMantenimientoProximo evento);

    record EventoOrdenAsignada(
            Long ordenId,
            String maquinaNombre,
            TipoOrden tipo,
            String tecnicoEmail,
            LocalDate fechaProgramada,
            Instant ocurridoEn) {}

    record EventoEstadoCambiado(
            Long ordenId,
            EstadoOrden estadoAnterior,
            EstadoOrden estadoNuevo,
            List<String> destinatarios,
            Instant ocurridoEn) {

        public EventoEstadoCambiado {
            destinatarios = destinatarios == null ? List.of() : List.copyOf(destinatarios);
        }
    }

    record EventoMantenimientoProximo(
            Long ordenId,
            String maquinaNombre,
            LocalDate fechaProgramada,
            String tecnicoEmail,
            Instant ocurridoEn) {}
}

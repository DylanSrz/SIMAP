package com.simap.core.mantenimientos.application;

import com.simap.core.mantenimientos.domain.EstadoOrden;
import com.simap.core.mantenimientos.domain.OrdenMantenimiento;
import com.simap.core.mantenimientos.domain.TipoOrden;

import java.util.List;
import java.util.Optional;

public interface RepositorioOrdenesMantenimiento {

    OrdenMantenimiento guardar(OrdenMantenimiento orden);

    Optional<OrdenMantenimiento> buscarPorId(Long id);

    List<OrdenMantenimiento> buscarPorFiltros(FiltroOrdenes filtro);

    boolean existeOtraCorrectivaEnEjecucion(Long maquinaId, Long ordenExcluidaId);

    record FiltroOrdenes(
            EstadoOrden estado,
            TipoOrden tipo,
            Long areaId,
            Long tecnicoAsignadoId,
            Long maquinaId) {

        public static FiltroOrdenes vacio() {
            return new FiltroOrdenes(null, null, null, null, null);
        }
    }
}

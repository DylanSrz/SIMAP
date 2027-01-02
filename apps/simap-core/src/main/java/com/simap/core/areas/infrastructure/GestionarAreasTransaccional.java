package com.simap.core.areas.infrastructure;

import com.simap.core.areas.application.AreaNoEncontradaException;
import com.simap.core.areas.application.AreaPadreNoEncontradaException;
import com.simap.core.areas.application.GestionarAreas;
import com.simap.core.areas.domain.Area;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.function.Supplier;

/**
 * Utiliza la transacción existente o inicia una nueva si es necesario.
 */
final class GestionarAreasTransaccional implements GestionarAreas {

    private final GestionarAreas servicio;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate escritura;

    GestionarAreasTransaccional(GestionarAreas servicio, JdbcTemplate jdbc, PlatformTransactionManager gestor) {
        this.servicio = servicio;
        this.jdbc = jdbc;
        this.escritura = new TransactionTemplate(gestor);
        this.escritura.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);
        this.escritura.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    @Override
    public Area crear(String codigo, String nombre, String descripcion, Long areaPadreId) {
        return escribir(() -> {
            if (areaPadreId != null && areaPadreId > 0 && !bloquearAreaYAncestros(areaPadreId)) {
                throw new AreaPadreNoEncontradaException(areaPadreId);
            }
            return servicio.crear(codigo, nombre, descripcion, areaPadreId);
        });
    }

    @Override
    public Area consultar(long areaId) {
        return servicio.consultar(areaId);
    }

    @Override
    public List<Area> listar() {
        return servicio.listar();
    }

    @Override
    public Area renombrar(long areaId, String nuevoNombre) {
        return escribir(() -> servicio.renombrar(areaId, nuevoNombre));
    }

    @Override
    public Area desactivar(long areaId) {
        return escribir(() -> {
            if (areaId > 0 && !bloquearAreaYAncestros(areaId)) {
                throw new AreaNoEncontradaException(areaId);
            }
            return servicio.desactivar(areaId);
        });
    }

    /**
     * Bloquea desde el área indicada hasta sus ancestros, en orden ascendente por ID.
     * La jerarquía permanece fija porque el módulo no permite trasladar áreas.
     */
    private boolean bloquearAreaYAncestros(long areaId) {
        return !jdbc.queryForList("""
                WITH RECURSIVE rama(id, area_padre_id) AS (
                    SELECT id, area_padre_id FROM area WHERE id = ?
                    UNION
                    SELECT padre.id, padre.area_padre_id
                    FROM area padre JOIN rama hija ON padre.id = hija.area_padre_id
                )
                SELECT a.id FROM area a JOIN rama r ON a.id = r.id
                ORDER BY a.id
                FOR UPDATE OF a
                """, Long.class, areaId).isEmpty();
    }

    private <T> T escribir(Supplier<T> operacion) {
        return escritura.execute(estado -> {
            // REQUIRED hereda el aislamiento exterior. Verificamos la conexión antes de operar.
            if (!estado.isNewTransaction()
                    && !"read committed".equals(jdbc.queryForObject("SHOW transaction_isolation", String.class))) {
                throw new IllegalTransactionStateException("La gestión de áreas requiere aislamiento READ COMMITTED");
            }
            return operacion.get();
        });
    }
}

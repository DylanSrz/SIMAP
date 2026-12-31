package com.simap.core.areas.infrastructure;

import com.simap.core.areas.application.AreaNoEncontradaException;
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
        return escribir(() -> servicio.crear(codigo, nombre, descripcion, areaPadreId));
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
            if (areaId <= 0) {
                // La aplicación conserva la validación y el mensaje del identificador.
                servicio.consultar(areaId);
            }
            bloquearArea(areaId);
            return servicio.desactivar(areaId);
        });
    }

    /**
     * Protocolo propuesto para la HU #35.
     * Evita incorporar motores activos en áreas que se están desactivando.
     * Las operaciones de motores deben bloquear las áreas por ID ascendente,
     * verificar que el destino esté activo y mantener los bloqueos hasta
     * finalizar la transacción.
     */
    private void bloquearArea(long areaId) {
        if (jdbc.queryForList("SELECT id FROM area WHERE id = ? FOR UPDATE", Long.class, areaId).isEmpty()) {
            throw new AreaNoEncontradaException(areaId);
        }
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

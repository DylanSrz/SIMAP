package com.simap.core.usuarios.infrastructure;

import com.simap.core.usuarios.application.EjecutarEscrituraRoles;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.function.Supplier;

@Component
class EjecutarEscrituraRolesJdbc implements EjecutarEscrituraRoles {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate escritura;

    EjecutarEscrituraRolesJdbc(JdbcTemplate jdbc, PlatformTransactionManager gestor) {
        this.jdbc = jdbc;
        escritura = new TransactionTemplate(gestor);
        escritura.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);
        escritura.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    @Override
    public <T> T ejecutar(Supplier<T> operacion) {
        return escritura.execute(estado -> {
            if (!estado.isNewTransaction()
                    && !"read committed".equals(jdbc.queryForObject("SHOW transaction_isolation", String.class))) {
                throw new IllegalTransactionStateException("La gestión de roles requiere aislamiento READ COMMITTED");
            }
            bloquearAdministrador();
            // La siguiente sentencia ve lo confirmado por el escritor que liberó el bloqueo.
            return operacion.get();
        });
    }

    private void bloquearAdministrador() {
        try {
            // Serializa escritores y coordina con FOR UPDATE de la semilla sin bloquear las referencias por clave.
            jdbc.queryForObject("""
                    SELECT id FROM rol WHERE nombre = 'ADMINISTRADOR' AND es_sistema FOR NO KEY UPDATE
                    """, Long.class);
        } catch (EmptyResultDataAccessException error) {
            throw new IllegalStateException("Falta el rol de sistema ADMINISTRADOR para coordinar la escritura", error);
        }
    }
}

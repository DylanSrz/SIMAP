package com.simap.core.usuarios.infrastructure;

import com.simap.core.usuarios.application.RepositorioAdministradorSemilla;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.SQLException;

@Repository
class RepositorioAdministradorSemillaJdbc implements RepositorioAdministradorSemilla {

    private static final String ROL = "ADMINISTRADOR";

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaccion;

    RepositorioAdministradorSemillaJdbc(JdbcTemplate jdbc, PlatformTransactionManager gestor) {
        this.jdbc = jdbc;
        this.transaccion = new TransactionTemplate(gestor);
        // Una transacción propia evita heredar un aislamiento que conserve una vista anterior al bloqueo.
        transaccion.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        transaccion.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    @Override
    public boolean existeAdministrador() {
        try {
            return jdbc.queryForObject("""
                    SELECT EXISTS (
                        SELECT 1 FROM usuario u
                        JOIN rol r ON r.id = u.rol_id
                        WHERE r.nombre = ?
                    )
                    """, Boolean.class, ROL);
        } catch (DataAccessException error) {
            throw new IllegalStateException(
                    "No se pudo consultar la existencia de administradores" + diagnosticoSqlState(error));
        }
    }

    private static String diagnosticoSqlState(RuntimeException error) {
        // Los mensajes y las causas del controlador pueden revelar datos de la conexión.
        for (Throwable causa = error; causa != null; causa = causa.getCause()) {
            if (causa instanceof SQLException sql) {
                String estado = sql.getSQLState();
                if (estado != null && estado.matches("[A-Z0-9]{5}")) {
                    return " (SQLState " + estado + ")";
                }
            }
        }
        return "";
    }

    @Override
    public void crearActivoSiNoExiste(String nombreCompleto, String correo, String contrasenaHash) {
        try {
            transaccion.executeWithoutResult(estado -> crearBajoBloqueo(nombreCompleto, correo, contrasenaHash));
        } catch (DataAccessException | TransactionException error) {
            throw new IllegalStateException(
                    "No se pudo completar la transacción del administrador semilla" + diagnosticoSqlState(error));
        }
    }

    private void crearBajoBloqueo(String nombreCompleto, String correo, String contrasenaHash) {
        // Se sanitizan los fallos JDBC antes de que Spring pueda registrarlos al revertir.
        try {
            // El rol ya existe antes del primer usuario y sirve de bloqueo común a todos los arranques.
            long rolId = jdbc.queryForObject(
                    "SELECT id FROM rol WHERE nombre = ? FOR UPDATE", Long.class, ROL);

            // En READ COMMITTED esta nueva consulta ve lo que confirmó el arranque anterior.
            if (!existeAdministrador()) {
                insertarActivo(rolId, nombreCompleto, correo, contrasenaHash);
            }
        } catch (EmptyResultDataAccessException error) {
            throw new IllegalStateException("Falta el rol ADMINISTRADOR para crear el administrador semilla");
        } catch (DuplicateKeyException error) {
            throw new IllegalStateException(
                    "Conflicto de clave única al crear el administrador semilla" + diagnosticoSqlState(error));
        } catch (DataAccessException error) {
            throw new IllegalStateException(
                    "No se pudo completar la creación del administrador semilla" + diagnosticoSqlState(error));
        }
    }

    private void insertarActivo(long rolId, String nombreCompleto, String correo, String contrasenaHash) {
        // La asignación directa evita las trazas de StatementCreatorUtils en Spring.
        // El controlador JDBC y PostgreSQL tienen su propia configuración de logging.
        int filas = jdbc.update("""
                INSERT INTO usuario (rol_id, nombre_completo, correo, contrasena_hash, activo, activado_en)
                VALUES (?, ?, ?, ?, TRUE, CURRENT_TIMESTAMP)
                ON CONFLICT (correo) DO NOTHING
                """, sentencia -> {
            sentencia.setLong(1, rolId);
            sentencia.setString(2, nombreCompleto);
            sentencia.setString(3, correo);
            sentencia.setString(4, contrasenaHash);
        });
        // El conflicto de correo omite la fila en PostgreSQL, pero debe impedir el arranque.
        if (filas == 0) {
            throw new IllegalStateException(
                    "No se pudo crear el administrador semilla: SIMAP_ADMIN_EMAIL ya pertenece a otro usuario");
        }
    }
}

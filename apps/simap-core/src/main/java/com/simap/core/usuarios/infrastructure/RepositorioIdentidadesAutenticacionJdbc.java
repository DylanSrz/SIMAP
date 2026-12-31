package com.simap.core.usuarios.infrastructure;

import com.simap.core.usuarios.application.RepositorioIdentidadesAutenticacion;
import com.simap.core.usuarios.domain.IdentidadAutenticable;
import com.simap.core.usuarios.domain.NormalizacionCorreo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Repository
class RepositorioIdentidadesAutenticacionJdbc implements RepositorioIdentidadesAutenticacion {

    private static final int TAMANO_LOTE = 256;
    private static final Logger LOG = LoggerFactory.getLogger(RepositorioIdentidadesAutenticacionJdbc.class);

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaccion;

    RepositorioIdentidadesAutenticacionJdbc(JdbcTemplate jdbc, PlatformTransactionManager gestor) {
        this.jdbc = jdbc;
        transaccion = new TransactionTemplate(gestor);
        // La búsqueda y la carga de permisos deben compartir una misma instantánea.
        transaccion.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        transaccion.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        transaccion.setReadOnly(true);
    }

    @Override
    public Resultado buscarPorCorreoNormalizado(String correoNormalizado) {
        if (correoNormalizado == null) {
            return new Resultado.Inexistente();
        }
        try {
            return transaccion.execute(estado -> buscarEnInstantanea(correoNormalizado));
        } catch (DataAccessException | TransactionException error) {
            // El gestor también puede fallar al abrir, confirmar o revertir la transacción.
            registrarFallo("gestionar la transacción de autenticación", error);
            throw falloDeConsulta();
        }
    }

    private Resultado buscarEnInstantanea(String correoNormalizado) {
        try {
            // El cursor acota la memoria del cliente. Para confirmar una coincidencia única hay que recorrer todas las filas.
            // Normalizamos en Java porque PostgreSQL puede aplicar reglas distintas de Locale.ROOT.
            List<Long> candidatos = jdbc.query("SELECT id, correo FROM usuario",
                    sentencia -> sentencia.setFetchSize(TAMANO_LOTE), filas -> {
                        List<Long> coincidencias = new ArrayList<>(2);
                        while (coincidencias.size() < 2 && filas.next()) {
                            if (correoNormalizado.equals(NormalizacionCorreo.normalizar(filas.getString("correo")))) {
                                coincidencias.add(filas.getLong("id"));
                            }
                        }
                        return coincidencias;
                    });
            return switch (candidatos.size()) {
                case 0 -> new Resultado.Inexistente();
                case 1 -> new Resultado.Unica(cargarIdentidad(candidatos.getFirst()));
                default -> new Resultado.Ambigua();
            };
        } catch (DataAccessException error) {
            // Sanitizamos antes de revertir. Spring puede registrar la excepción original si también falla el rollback.
            registrarFallo("consultar la identidad y los permisos", error);
            throw falloDeConsulta();
        }
    }

    private IdentidadAutenticable cargarIdentidad(long usuarioId) {
        return jdbc.query("""
                SELECT u.activo AS usuario_activo, r.activo AS rol_activo, u.contrasena_hash, p.codigo
                FROM usuario u
                JOIN rol r ON r.id = u.rol_id
                LEFT JOIN rol_permiso rp ON rp.rol_id = r.id
                LEFT JOIN permiso p ON p.id = rp.permiso_id
                WHERE u.id = ?
                """, sentencia -> sentencia.setLong(1, usuarioId), filas -> {
                    if (!filas.next()) {
                        throw falloDeConsulta();
                    }
                    boolean usuarioActivo = filas.getBoolean("usuario_activo");
                    boolean rolActivo = filas.getBoolean("rol_activo");
                    String hash = filas.getString("contrasena_hash");
                    Set<String> permisos = new HashSet<>();
                    do {
                        String codigo = filas.getString("codigo");
                        if (codigo != null) {
                            permisos.add(codigo);
                        }
                    } while (filas.next());
                    return new IdentidadAutenticable(usuarioId, usuarioActivo, rolActivo, hash, permisos);
                });
    }

    private static IllegalStateException falloDeConsulta() {
        return new IllegalStateException("No se pudo consultar la identidad para autenticación");
    }

    private static void registrarFallo(String operacion, RuntimeException error) {
        for (Throwable causa = error; causa != null; causa = causa.getCause()) {
            if (causa instanceof SQLException sql) {
                String estado = sql.getSQLState();
                if (estado != null && estado.matches("[0-9A-Z]{5}")) {
                    LOG.error("Fallo JDBC al {} (SQLState {})", operacion, estado);
                    return;
                }
            }
        }
        LOG.error("Fallo JDBC al {}", operacion);
    }
}

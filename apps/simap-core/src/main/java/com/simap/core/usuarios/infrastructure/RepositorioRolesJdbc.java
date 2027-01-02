package com.simap.core.usuarios.infrastructure;

import com.simap.core.usuarios.application.NombreRolDuplicadoException;
import com.simap.core.usuarios.application.RepositorioRoles;
import com.simap.core.usuarios.application.RolConUsuariosAsociadosException;
import com.simap.core.usuarios.application.RolNoEncontradoException;
import com.simap.core.usuarios.domain.Rol;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Repository
class RepositorioRolesJdbc implements RepositorioRoles {

    private static final String CONSULTA = """
            SELECT r.id, r.nombre, r.descripcion, r.es_sistema, r.es_plantilla, r.activo,
                   COALESCE(array_agg(p.codigo) FILTER (WHERE p.codigo IS NOT NULL), '{}') AS permisos
            FROM rol r
            LEFT JOIN rol_permiso rp ON rp.rol_id = r.id
            LEFT JOIN permiso p ON p.id = rp.permiso_id
            """;

    private static final RowMapper<Rol> MAPEADOR = (fila, numero) -> new Rol(
            fila.getLong("id"), fila.getString("nombre"), fila.getString("descripcion"),
            fila.getBoolean("es_sistema"), fila.getBoolean("es_plantilla"), fila.getBoolean("activo"),
            Set.of((String[]) fila.getArray("permisos").getArray()));

    private final JdbcTemplate jdbc;

    RepositorioRolesJdbc(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Rol> buscarPorId(long rolId) {
        return jdbc.query(CONSULTA + "WHERE r.id = ? GROUP BY r.id", MAPEADOR, rolId).stream().findFirst();
    }

    @Override
    public List<Rol> listar() {
        return jdbc.query(CONSULTA + "GROUP BY r.id", MAPEADOR);
    }

    @Override
    public boolean existePorClaveNombre(String claveNombre, Long rolIdExcluido) {
        // El bloqueo común protege la comparación Java hasta el commit, incluso para nombres históricos.
        return jdbc.query("SELECT nombre FROM rol WHERE id IS DISTINCT FROM ?", filas -> {
            while (filas.next()) {
                if (claveNombre.equals(Rol.claveNombre(filas.getString("nombre")))) {
                    return true;
                }
            }
            return false;
        }, rolIdExcluido);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Rol guardarNuevo(Rol rol) {
        long id;
        try {
            id = jdbc.queryForObject("""
                    INSERT INTO rol (nombre, descripcion, activo) VALUES (?, ?, ?) RETURNING id
                    """, Long.class, rol.nombre(), rol.descripcion(), rol.activo());
        } catch (DuplicateKeyException error) {
            throw traducirDuplicado(error, rol.nombre());
        }
        return asignarPermisos(id, rol.permisos());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Rol actualizar(Rol rol) {
        int filas;
        try {
            filas = jdbc.update("""
                    UPDATE rol SET nombre = ?, descripcion = ?, activo = ?, actualizado_en = CURRENT_TIMESTAMP
                    WHERE id = ?
                    """, rol.nombre(), rol.descripcion(), rol.activo(), rol.id());
        } catch (DuplicateKeyException error) {
            throw traducirDuplicado(error, rol.nombre());
        }
        if (filas == 0) {
            throw new RolNoEncontradoException(rol.id());
        }
        jdbc.update("DELETE FROM rol_permiso WHERE rol_id = ?", rol.id());
        return asignarPermisos(rol.id(), rol.permisos());
    }

    private Rol asignarPermisos(long rolId, Set<String> permisos) {
        int filas = jdbc.update("""
                INSERT INTO rol_permiso (rol_id, permiso_id)
                SELECT ?, id FROM permiso WHERE codigo = ANY (?)
                """, rolId, permisos.toArray(String[]::new));
        if (filas != permisos.size()) {
            throw new IllegalStateException("El catálogo cambió durante la asignación de permisos");
        }
        return buscarPorId(rolId).orElseThrow(() -> new RolNoEncontradoException(rolId));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void eliminar(long rolId) {
        try {
            if (jdbc.update("DELETE FROM rol WHERE id = ?", rolId) == 0) {
                throw new RolNoEncontradoException(rolId);
            }
        } catch (DataIntegrityViolationException error) {
            if (!esRestriccion(error, "23503", "usuario_rol_id_fkey")) {
                throw error;
            }
            var conflicto = new RolConUsuariosAsociadosException(rolId);
            conflicto.initCause(error);
            throw conflicto;
        }
    }

    private static RuntimeException traducirDuplicado(DuplicateKeyException error, String nombre) {
        if (!esRestriccion(error, "23505", "rol_nombre_key")) {
            return error;
        }
        var conflicto = new NombreRolDuplicadoException(nombre);
        conflicto.initCause(error);
        return conflicto;
    }

    private static boolean esRestriccion(DataIntegrityViolationException error, String estado, String nombre) {
        if (!(error.getMostSpecificCause() instanceof SQLException sql) || !estado.equals(sql.getSQLState())) {
            return false;
        }
        // El controlador PostgreSQL solo está en el classpath de ejecución.
        try {
            Object detalle = sql.getClass().getMethod("getServerErrorMessage").invoke(sql);
            return detalle != null && nombre.equals(detalle.getClass().getMethod("getConstraint").invoke(detalle));
        } catch (ReflectiveOperationException fallo) {
            error.addSuppressed(fallo);
            return false;
        }
    }
}

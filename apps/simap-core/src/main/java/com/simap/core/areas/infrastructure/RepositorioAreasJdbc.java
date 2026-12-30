package com.simap.core.areas.infrastructure;

import com.simap.core.areas.application.AreaPadreNoEncontradaException;
import com.simap.core.areas.application.CodigoAreaDuplicadoException;
import com.simap.core.areas.application.NombreAreaDuplicadoException;
import com.simap.core.areas.application.RepositorioAreas;
import com.simap.core.areas.domain.Area;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

@Repository
class RepositorioAreasJdbc implements RepositorioAreas {

    private static final String COLUMNAS = "id, codigo, nombre, descripcion, area_padre_id, activo";
    // La comparación debe coincidir con el índice único creado en V3.
    private static final String COMPARAR_NOMBRE = """
            lower(nombre COLLATE pg_catalog."und-x-icu") COLLATE pg_catalog."C"
                = lower(CAST(? AS text) COLLATE pg_catalog."und-x-icu") COLLATE pg_catalog."C"
            """;

    private static final RowMapper<Area> MAPEADOR = (fila, numero) -> Area.reconstruir(
            fila.getLong("id"),
            fila.getString("codigo"),
            fila.getString("nombre"),
            fila.getString("descripcion"),
            fila.getObject("area_padre_id", Long.class),
            fila.getBoolean("activo"));

    private final JdbcTemplate jdbc;

    RepositorioAreasJdbc(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Area guardarNueva(Area area) {
        try {
            return jdbc.queryForObject("""
                    INSERT INTO area (codigo, nombre, descripcion, area_padre_id)
                    VALUES (?, ?, ?, ?)
                    RETURNING
                    """ + COLUMNAS, MAPEADOR, area.codigo(), area.nombre(), area.descripcion(), area.areaPadreId());
        } catch (DataIntegrityViolationException error) {
            throw traducirConflicto(error, area.nombre(), area.codigo(), area.areaPadreId());
        }
    }

    @Override
    public Optional<Area> buscarPorId(long areaId) {
        return jdbc.query("SELECT " + COLUMNAS + " FROM area WHERE id = ?", MAPEADOR, areaId).stream().findFirst();
    }

    @Override
    public List<Area> listar() {
        return jdbc.query("SELECT " + COLUMNAS + " FROM area ORDER BY id ASC", MAPEADOR);
    }

    @Override
    public boolean existePorNombre(String nombre) {
        return jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM area WHERE " + COMPARAR_NOMBRE + ")",
                Boolean.class, nombre);
    }

    @Override
    public boolean existePorNombreExcluyendoArea(String nombre, long areaId) {
        return jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM area WHERE " + COMPARAR_NOMBRE + " AND id <> ?)",
                Boolean.class, nombre, areaId);
    }

    @Override
    public boolean existePorCodigo(String codigo) {
        return jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM area WHERE codigo = ?)", Boolean.class, codigo);
    }

    @Override
    public Optional<Area> actualizarNombre(long areaId, String nombre) {
        try {
            return jdbc.query("""
                    UPDATE area
                    SET nombre = ?, actualizado_en = NOW()
                    WHERE id = ?
                    RETURNING
                    """ + COLUMNAS, MAPEADOR, nombre, areaId).stream().findFirst();
        } catch (DataIntegrityViolationException error) {
            throw traducirConflicto(error, nombre, null, null);
        }
    }

    @Override
    public Optional<Area> marcarInactiva(long areaId) {
        return jdbc.query("""
                UPDATE area
                SET activo = FALSE, actualizado_en = NOW()
                WHERE id = ?
                RETURNING
                """ + COLUMNAS, MAPEADOR, areaId).stream().findFirst();
    }

    private static RuntimeException traducirConflicto(
            DataIntegrityViolationException error, String nombre, String codigo, Long areaPadreId) {
        if (!(error.getMostSpecificCause() instanceof SQLException sql)) {
            return error;
        }

        String estado = sql.getSQLState();
        if (!"23505".equals(estado) && !"23503".equals(estado)) {
            return error;
        }

        String restriccion = obtenerRestriccion(sql);
        RuntimeException traducida;
        if ("23505".equals(estado) && "uq_area_nombre_sin_mayusculas".equals(restriccion)) {
            traducida = new NombreAreaDuplicadoException(nombre);
        } else if ("23505".equals(estado) && "area_codigo_key".equals(restriccion) && codigo != null) {
            traducida = new CodigoAreaDuplicadoException(codigo);
        } else if ("23503".equals(estado) && "area_area_padre_id_fkey".equals(restriccion) && areaPadreId != null) {
            traducida = new AreaPadreNoEncontradaException(areaPadreId);
        } else {
            return error;
        }
        traducida.initCause(error);
        return traducida;
    }

    private static String obtenerRestriccion(SQLException error) {
        // El controlador está disponible en ejecución. Su API pública expone la restricción sin analizar el mensaje.
        try {
            Object detalle = error.getClass().getMethod("getServerErrorMessage").invoke(error);
            if (detalle != null) {
                return (String) detalle.getClass().getMethod("getConstraint").invoke(detalle);
            }
        } catch (ReflectiveOperationException fallo) {
            error.addSuppressed(fallo);
        }
        return null;
    }
}

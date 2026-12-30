package com.simap.core;

import com.simap.core.areas.domain.Area;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

class MigracionUnicidadNombreAreaTest extends SoportePostgresTest {

    private static final String INDICE_NOMBRE = "uq_area_nombre_sin_mayusculas";
    private static final String ESPACIOS_UNICODE =
            "\t\n\u000B\f\r \u0085\u00A0\u1680\u2000\u2001\u2002\u2003\u2004\u2005"
                    + "\u2006\u2007\u2008\u2009\u200A\u2028\u2029\u202F\u205F\u3000";

    private JdbcTemplate jdbc;

    @BeforeEach
    void preparaUnaBaseAislada() {
        String base = "areas_" + UUID.randomUUID().toString().replace("-", "");
        String url = POSTGRES.getJdbcUrl();
        var administrador = new JdbcTemplate(new DriverManagerDataSource(
                url, POSTGRES.getUsername(), POSTGRES.getPassword()));
        // La colación C de la base comprueba que la comparación del nombre no dependa del locale por defecto.
        administrador.execute("CREATE DATABASE " + base + " TEMPLATE template0 LC_COLLATE 'C' LC_CTYPE 'C'");
        jdbc = new JdbcTemplate(new DriverManagerDataSource(
                url.replace("/" + POSTGRES.getDatabaseName(), "/" + base),
                POSTGRES.getUsername(), POSTGRES.getPassword()));
    }

    @Test
    void creaUnIndiceUnicoGlobalQueIncluyeLasAreasInactivas() {
        migrarHasta("3");
        assertThat(jdbc.queryForObject("""
                SELECT indisunique AND indisvalid AND indpred IS NULL
                FROM pg_index
                WHERE indexrelid = 'uq_area_nombre_sin_mayusculas'::regclass
                """, Boolean.class)).isTrue();

        insertarArea("BOD-01", "Bodega", true);
        insertarArea("BOD-02", "Almacén", false);

        assertThatThrownBy(() -> insertarArea("BOD-03", "Bodega", true))
                .isInstanceOf(DataIntegrityViolationException.class).rootCause().hasMessageContaining(INDICE_NOMBRE);
        assertThatThrownBy(() -> insertarArea("BOD-04", "BODEGA", false))
                .isInstanceOf(DataIntegrityViolationException.class).rootCause().hasMessageContaining(INDICE_NOMBRE);
        assertThatThrownBy(() -> insertarArea("BOD-05", "ALMACÉN", true))
                .isInstanceOf(DataIntegrityViolationException.class).rootCause().hasMessageContaining(INDICE_NOMBRE);
    }

    @Test
    void permiteCambiarLaEscrituraDelNombrePropioYRechazaConflictosAlRenombrar() {
        migrarHasta("3");
        long bodega = insertarArea("BOD-01", "Bodega", true);
        insertarArea("ALM-01", "Almacén", false);

        assertThat(jdbc.update("UPDATE area SET nombre = ? WHERE id = ?", "Bodega", bodega)).isEqualTo(1);
        assertThat(jdbc.update("UPDATE area SET nombre = ? WHERE id = ?", "BODEGA", bodega)).isEqualTo(1);
        assertThatThrownBy(() -> jdbc.update("UPDATE area SET nombre = ? WHERE id = ?", "ALMACÉN", bodega))
                .isInstanceOf(DataIntegrityViolationException.class).rootCause().hasMessageContaining(INDICE_NOMBRE);
        assertThat(jdbc.queryForObject("SELECT nombre FROM area WHERE id = ?", String.class, bodega))
                .isEqualTo("BODEGA");
    }

    @Test
    void conservaAcentosFormasUnicodeEspaciosInterioresYUnicidadDelCodigo() {
        migrarHasta("3");

        insertarArea("ALM", "Almacén", true);
        insertarArea("alm", "Almacen", true);
        insertarArea("ALM-02", "Almace\u0301n", true);
        insertarArea("ALM-03", "Almacén  Central", true);
        insertarArea("ALM-04", "Almacén Central", true);

        assertThatThrownBy(() -> insertarArea("ALM", "Área nueva", true))
                .isInstanceOf(DataIntegrityViolationException.class).rootCause().hasMessageContaining("area_codigo_key");
    }

    @Test
    void exigeNombresYCodigosNormalizadosEnLasEscrituras() {
        migrarHasta("3");
        long areaId = insertarArea("BOD-01", "Bodega", true);

        assertThatThrownBy(() -> insertarArea("BOD-02", "\u00A0Bodega\t", false))
                .isInstanceOf(DataIntegrityViolationException.class).rootCause()
                .hasMessageContaining("ck_area_nombre_normalizado");
        assertThatThrownBy(() -> insertarArea("BOD-03\u3000", "Almacén", true))
                .isInstanceOf(DataIntegrityViolationException.class).rootCause()
                .hasMessageContaining("ck_area_codigo_normalizado");
        assertThatThrownBy(() -> jdbc.update("UPDATE area SET nombre = ? WHERE id = ?", "Patio\n", areaId))
                .isInstanceOf(DataIntegrityViolationException.class).rootCause()
                .hasMessageContaining("ck_area_nombre_normalizado");
        assertThatThrownBy(() -> insertarArea("BOD-04", "", true))
                .isInstanceOf(DataIntegrityViolationException.class).rootCause()
                .hasMessageContaining("ck_area_nombre_normalizado");
        assertThatThrownBy(() -> insertarArea("", "Patio", true))
                .isInstanceOf(DataIntegrityViolationException.class).rootCause()
                .hasMessageContaining("ck_area_codigo_normalizado");
    }

    @Test
    void normalizaComoElDominioYConservaLaIdentidadYLasRelacionesExistentes() {
        migrarHasta("2");
        long padre = insertarArea("PLANTA", "Planta", true);
        String codigo = " \t\u00A0Bod  A\u202F\u3000";
        String nombre = ESPACIOS_UNICODE + "Bodéga\u00A0  Central" + ESPACIOS_UNICODE;
        long hija = insertarArea(codigo, nombre, false);
        jdbc.update("UPDATE area SET area_padre_id = ?, descripcion = ? WHERE id = ?", padre, "Patio", hija);
        jdbc.update("""
                INSERT INTO maquina (area_id, tipo_maquina_id, codigo_interno, nombre)
                SELECT ?, id, 'MOT-01', 'Motor de prueba' FROM tipo_maquina WHERE codigo = 'MOTOR_ELECTRICO'
                """, hija);
        Area reconstruida = Area.reconstruir(hija, codigo, nombre, "Patio", padre, false);

        migrarHasta("3");

        assertThat(jdbc.queryForList("""
                SELECT codigo, nombre, descripcion, area_padre_id, activo
                FROM area WHERE id = ?
                """, hija)).extracting(fila -> fila.get("codigo"), fila -> fila.get("nombre"),
                fila -> fila.get("descripcion"), fila -> fila.get("area_padre_id"), fila -> fila.get("activo"))
                .containsExactly(tuple(reconstruida.codigo(), reconstruida.nombre(), "Patio", padre, false));
        assertThat(jdbc.queryForObject("SELECT area_id FROM maquina WHERE codigo_interno = 'MOT-01'", Long.class))
                .isEqualTo(hija);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Bodega", "BODEGA", " Bodega ", "\u00A0BODEGA\u3000"})
    void fallaSinCambiosSiLosNombresPreexistentesColisionan(String nombreEnConflicto) {
        migrarHasta("2");
        long primera = insertarArea("BOD-01", "Bodega", true);
        long segunda = insertarArea("BOD-02", nombreEnConflicto, false);

        comprobarRechazo("nombre", "{" + primera + "," + segunda + "}");

        assertThat(jdbc.queryForList("SELECT nombre FROM area ORDER BY id", String.class))
                .containsExactly("Bodega", nombreEnConflicto);
    }

    @Test
    void fallaSinCambiosSiLosCodigosPreexistentesColisionanAlRecortarlos() {
        migrarHasta("2");
        long primera = insertarArea("BOD-01", " Bodega ", true);
        long segunda = insertarArea("\u00A0BOD-01\t", "Almacén", false);

        comprobarRechazo("código", "{" + primera + "," + segunda + "}");

        assertThat(jdbc.queryForList("SELECT codigo FROM area ORDER BY id", String.class))
                .containsExactly("BOD-01", "\u00A0BOD-01\t");
        assertThat(jdbc.queryForObject("SELECT nombre FROM area WHERE id = ?", String.class, primera))
                .isEqualTo(" Bodega ");
    }

    @Test
    void fallaSiUnNombrePreexistenteQuedaVacioAlNormalizarlo() {
        migrarHasta("2");
        long areaId = insertarArea("BOD-01", ESPACIOS_UNICODE, true);

        comprobarRechazo("nombre", "{" + areaId + "}");
    }

    private void migrarHasta(String version) {
        Flyway.configure().dataSource(jdbc.getDataSource()).target(version).load().migrate();
    }

    private long insertarArea(String codigo, String nombre, boolean activa) {
        return jdbc.queryForObject("""
                INSERT INTO area (codigo, nombre, activo) VALUES (?, ?, ?) RETURNING id
                """, Long.class, codigo, nombre, activa);
    }

    private void comprobarRechazo(String campo, String ids) {
        assertThatThrownBy(() -> migrarHasta("3"))
                .isInstanceOf(FlywayException.class).rootCause()
                .hasMessageContaining(campo + " vacío o duplicado").hasMessageContaining(ids);
        assertThat(jdbc.queryForObject("SELECT to_regclass(?)::text", String.class, INDICE_NOMBRE)).isNull();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM flyway_schema_history WHERE version = '3'", Long.class))
                .isZero();
    }
}

package com.simap.core.areas.infrastructure;

import com.simap.core.SoportePostgresTest;
import com.simap.core.areas.application.AreaPadreNoEncontradaException;
import com.simap.core.areas.application.CodigoAreaDuplicadoException;
import com.simap.core.areas.application.NombreAreaDuplicadoException;
import com.simap.core.areas.domain.Area;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.postgresql.util.PSQLException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AdaptadoresAreasJdbcTest extends SoportePostgresTest {

    private JdbcTemplate jdbc;
    private RepositorioAreasJdbc areas;
    private ConsultarMotoresActivosDeAreaJdbc motores;

    @BeforeEach
    void preparaUnaBaseAislada() {
        String base = "areas_jdbc_" + UUID.randomUUID().toString().replace("-", "");
        String url = POSTGRES.getJdbcUrl();
        String rutaBase = "/" + POSTGRES.getDatabaseName();
        var administrador = new JdbcTemplate(new DriverManagerDataSource(
                url.replace(rutaBase, "/postgres"), POSTGRES.getUsername(), POSTGRES.getPassword()));
        // La colación por defecto difiere de ICU raíz, que usa el índice de nombres.
        administrador.execute("CREATE DATABASE " + base + " TEMPLATE template0 LC_COLLATE 'C' LC_CTYPE 'C'");
        var datos = new DriverManagerDataSource(url.replace(rutaBase, "/" + base),
                POSTGRES.getUsername(), POSTGRES.getPassword());
        Flyway.configure().dataSource(datos).load().migrate();
        jdbc = new JdbcTemplate(datos);
        areas = new RepositorioAreasJdbc(jdbc);
        motores = new ConsultarMotoresActivosDeAreaJdbc(jdbc);
    }

    @Test
    void insertaYRecuperaAreasConYSinDatosOpcionales() {
        Area planta = areas.guardarNueva(Area.crear(" PL-01 ", " Planta ", null, null));
        Area bodega = areas.guardarNueva(Area.crear("BOD-01", "Bodega", "Acceso por el patio", planta.id()));
        Area inactiva = areas.marcarInactiva(bodega.id()).orElseThrow();

        assertThat(planta.id()).isPositive().isNotEqualTo(bodega.id());
        assertThat(planta.activa()).isTrue();
        assertThat(planta.codigo()).isEqualTo("PL-01");
        assertThat(planta.nombre()).isEqualTo("Planta");
        assertThat(planta.descripcion()).isNull();
        assertThat(planta.areaPadreId()).isNull();
        assertThat(bodega.id()).isPositive();
        assertThat(bodega.activa()).isTrue();
        assertThat(bodega.codigo()).isEqualTo("BOD-01");
        assertThat(bodega.nombre()).isEqualTo("Bodega");
        assertThat(bodega.descripcion()).isEqualTo("Acceso por el patio");
        assertThat(bodega.areaPadreId()).isEqualTo(planta.id());
        assertThat(inactiva.activa()).isFalse();
        assertThat(areas.buscarPorId(planta.id()).orElseThrow()).usingRecursiveComparison().isEqualTo(planta);
        assertThat(areas.buscarPorId(bodega.id()).orElseThrow()).usingRecursiveComparison().isEqualTo(inactiva);
    }

    @Test
    void listaPorIdentificadorEIncluyeAmbosEstados() {
        assertThat(areas.listar()).isEmpty();
        jdbc.update("INSERT INTO area (id, codigo, nombre, activo) VALUES (50, 'A', 'Almacén', FALSE)");
        jdbc.update("INSERT INTO area (id, codigo, nombre, activo) VALUES (10, 'Z', 'Zona', TRUE)");

        List<Area> listado = areas.listar();
        assertThat(listado).extracting(Area::id).containsExactly(10L, 50L);
        assertThat(listado).extracting(Area::activa).containsExactly(true, false);
    }

    @Test
    void devuelveVacioSiElAreaConsultadaOActualizadaNoExiste() {
        assertThat(areas.buscarPorId(42L)).isEmpty();
        assertThat(areas.actualizarNombre(42L, "Bodega")).isEmpty();
        assertThat(areas.marcarInactiva(42L)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Almacén  Central", "ALMACÉN  CENTRAL"})
    void traduceElConflictoDeNombreConUnAreaInactiva(String nombre) {
        Area existente = crearArea("ALM-01", "Almacén  Central");
        areas.marcarInactiva(existente.id());
        Area otra = crearArea("BOD-01", "Bodega");

        assertThat(areas.existePorNombre(nombre)).isTrue();
        assertThat(areas.existePorNombreExcluyendoArea(nombre, existente.id())).isFalse();
        assertThat(areas.existePorNombreExcluyendoArea(nombre, otra.id())).isTrue();
        assertThat(areas.existePorNombre("Almacen  Central")).isFalse();
        assertThat(areas.existePorNombre("Almacén Central")).isFalse();
        assertThatThrownBy(() -> crearArea("ALM-02", nombre)).isInstanceOf(NombreAreaDuplicadoException.class);
    }

    @Test
    void aplicaLaMismaConversionIcuEnLaConsultaYEnElIndice() {
        Area existente = crearArea("U-01", "İ");

        assertThat(areas.existePorNombre("i\u0307")).isTrue();
        assertThat(areas.existePorNombre("i")).isFalse();
        assertThat(areas.existePorNombreExcluyendoArea("i\u0307", existente.id())).isFalse();
        assertThatThrownBy(() -> crearArea("U-02", "i\u0307")).isInstanceOf(NombreAreaDuplicadoException.class);
        assertThat(crearArea("U-03", "i").nombre()).isEqualTo("i");
    }

    @Test
    void distingueVariantesDelCodigoYTraduceDuplicadosExactos() {
        crearArea("Bod-01", "Bodega");

        assertThat(areas.existePorCodigo("Bod-01")).isTrue();
        assertThat(areas.existePorCodigo("BOD-01")).isFalse();
        assertThat(crearArea("BOD-01", "Zona").codigo()).isEqualTo("BOD-01");
        assertThatThrownBy(() -> crearArea("Bod-01", "Patio")).isInstanceOf(CodigoAreaDuplicadoException.class);
    }

    @Test
    void traduceLaReferenciaAUnPadreInexistente() {
        assertThatThrownBy(() -> areas.guardarNueva(Area.crear("BOD-01", "Bodega", null, 42L)))
                .isInstanceOf(AreaPadreNoEncontradaException.class);
    }

    @Test
    void propagaRestriccionesDesconocidasConElDiagnosticoOriginal() {
        Area bodega = crearArea("BOD-01", "Bodega");
        jdbc.execute("ALTER TABLE area ADD CONSTRAINT prueba_descripcion_unica UNIQUE (descripcion)");
        areas.guardarNueva(Area.crear("P-01", "Patio", "Compartida", null));

        assertThatThrownBy(() -> areas.guardarNueva(Area.crear("P-02", "Zona", "Compartida", null)))
                .isInstanceOf(DataIntegrityViolationException.class).rootCause()
                .isInstanceOfSatisfying(PSQLException.class, error -> {
                    assertThat(error.getSQLState()).isEqualTo("23505");
                    assertThat(error.getServerErrorMessage().getConstraint()).isEqualTo("prueba_descripcion_unica");
                });
        assertThatThrownBy(() -> areas.actualizarNombre(bodega.id(), " Bodega"))
                .isInstanceOf(DataIntegrityViolationException.class).rootCause()
                .isInstanceOfSatisfying(PSQLException.class, error -> assertThat(error.getSQLState()).isEqualTo("23514"));
    }

    @Test
    void laExcepcionTraducidaPermiteRevertirLaTransaccionDelLlamador() {
        crearArea("BOD-01", "Bodega");
        var transaccion = new TransactionTemplate(new DataSourceTransactionManager(jdbc.getDataSource()));

        assertThatThrownBy(() -> transaccion.executeWithoutResult(estado -> {
            crearArea("P-01", "Patio");
            crearArea("P-02", "BODEGA");
        })).isInstanceOf(NombreAreaDuplicadoException.class);

        assertThat(areas.existePorCodigo("P-01")).isFalse();
    }

    @Test
    void actualizaSoloElNombreYElMetadatoDeActualizacion() {
        Area padre = crearArea("PLANTA", "Planta");
        Area bodega = areas.guardarNueva(Area.crear("BOD-01", "Bodega", "Patio", padre.id()));
        Area inactiva = areas.marcarInactiva(bodega.id()).orElseThrow();
        crearArea("ALM-01", "Almacén");
        OffsetDateTime creada = fijarActualizacionAnterior(bodega.id());

        Area renombrada = areas.actualizarNombre(bodega.id(), "BODEGA").orElseThrow();

        assertThat(renombrada).usingRecursiveComparison().ignoringFields("nombre").isEqualTo(inactiva);
        assertThat(renombrada.nombre()).isEqualTo("BODEGA");
        assertMetadatosActualizados(bodega.id(), creada);
        assertThat(areas.actualizarNombre(bodega.id(), "BODEGA").orElseThrow())
                .usingRecursiveComparison().isEqualTo(renombrada);
        assertThatThrownBy(() -> areas.actualizarNombre(bodega.id(), "ALMACÉN"))
                .isInstanceOf(NombreAreaDuplicadoException.class);
        assertThat(areas.buscarPorId(bodega.id()).orElseThrow()).usingRecursiveComparison().isEqualTo(renombrada);
    }

    @Test
    void conservaLaRelacionConMotoresAlRenombrarYDesactivar() {
        Area padre = crearArea("PLANTA", "Planta");
        Area bodega = areas.guardarNueva(Area.crear("BOD-01", "Bodega", "Patio", padre.id()));
        insertarMotor(bodega.id(), "MOT-01", "FUERA_DE_SERVICIO");
        Area renombrada = areas.actualizarNombre(bodega.id(), "Patio de motores").orElseThrow();
        OffsetDateTime creada = fijarActualizacionAnterior(bodega.id());

        Area inactiva = areas.marcarInactiva(bodega.id()).orElseThrow();

        assertThat(inactiva).usingRecursiveComparison().ignoringFields("activa").isEqualTo(renombrada);
        assertThat(inactiva.activa()).isFalse();
        assertMetadatosActualizados(bodega.id(), creada);
        assertThat(areas.marcarInactiva(bodega.id()).orElseThrow()).usingRecursiveComparison().isEqualTo(inactiva);
        assertThat(jdbc.queryForObject("""
                SELECT a.nombre FROM maquina m JOIN area a ON a.id = m.area_id
                WHERE m.codigo_interno = 'MOT-01' AND m.area_id = ?
                """, String.class, bodega.id())).isEqualTo("Patio de motores");
    }

    @Test
    void cuentaSoloLosEstadosActivosDelAreaConsultada() {
        Area bodega = crearArea("BOD-01", "Bodega");
        Area patio = crearArea("P-01", "Patio");
        assertThat(motores.contarPorArea(bodega.id())).isZero();

        insertarMotor(bodega.id(), "MOT-01", "PENDIENTE_ACTIVACION");
        insertarMotor(bodega.id(), "MOT-02", "FUERA_DE_SERVICIO");
        insertarMotor(patio.id(), "MOT-03", "ACTIVA");
        assertThat(motores.contarPorArea(bodega.id())).isZero();

        insertarMotor(bodega.id(), "MOT-04", "ACTIVA");
        assertThat(motores.contarPorArea(bodega.id())).isEqualTo(1L);
        insertarMotor(bodega.id(), "MOT-05", "EN_MANTENIMIENTO");
        assertThat(motores.contarPorArea(bodega.id())).isEqualTo(2L);
        assertThat(motores.contarPorArea(patio.id())).isEqualTo(1L);
    }

    @Test
    void cuentaMotoresDeTodosLosNivelesAunqueUnaSubareaEsteInactiva() {
        long planta = crearArea("PL-01", "Planta").id();
        long bodega = areas.guardarNueva(Area.crear("BOD-01", "Bodega", null, planta)).id();
        long sala = areas.guardarNueva(Area.crear("SAL-01", "Sala", null, bodega)).id();
        long patio = crearArea("PAT-01", "Patio").id();
        areas.marcarInactiva(bodega);

        insertarMotor(planta, "MOT-01", "ACTIVA");
        insertarMotor(bodega, "MOT-02", "EN_MANTENIMIENTO");
        insertarMotor(sala, "MOT-03", "ACTIVA");
        insertarMotor(sala, "MOT-04", "PENDIENTE_ACTIVACION");
        insertarMotor(bodega, "MOT-05", "FUERA_DE_SERVICIO");
        insertarMotor(patio, "MOT-06", "ACTIVA");

        assertThat(motores.contarPorArea(planta)).isEqualTo(3);
        assertThat(motores.contarPorArea(bodega)).isEqualTo(2);
        assertThat(motores.contarPorArea(sala)).isEqualTo(1);
    }

    @Test
    void terminaYCuentaCadaMotorUnaVezSiLaJerarquiaTieneUnCicloPrevio() {
        long planta = crearArea("PL-01", "Planta").id();
        long bodega = areas.guardarNueva(Area.crear("BOD-01", "Bodega", null, planta)).id();
        jdbc.update("UPDATE area SET area_padre_id = ? WHERE id = ?", bodega, planta);
        insertarMotor(planta, "MOT-01", "ACTIVA");
        insertarMotor(bodega, "MOT-02", "EN_MANTENIMIENTO");

        new TransactionTemplate(new DataSourceTransactionManager(jdbc.getDataSource())).executeWithoutResult(estado -> {
            jdbc.execute("SET LOCAL statement_timeout = '5s'");
            assertThat(motores.contarPorArea(planta)).isEqualTo(2);
        });
    }

    private Area crearArea(String codigo, String nombre) {
        return areas.guardarNueva(Area.crear(codigo, nombre, null, null));
    }

    private void insertarMotor(long areaId, String codigo, String estado) {
        assertThat(jdbc.update("""
                INSERT INTO maquina (area_id, tipo_maquina_id, codigo_interno, nombre, estado)
                SELECT ?, id, ?, 'Motor de prueba', ? FROM tipo_maquina WHERE codigo = 'MOTOR_ELECTRICO'
                """, areaId, codigo, estado)).isEqualTo(1);
    }

    private OffsetDateTime fijarActualizacionAnterior(long areaId) {
        return jdbc.queryForObject("""
                UPDATE area SET actualizado_en = TIMESTAMPTZ '2020-01-01 00:00:00+00'
                WHERE id = ? RETURNING creado_en
                """, OffsetDateTime.class, areaId);
    }

    private void assertMetadatosActualizados(long areaId, OffsetDateTime creada) {
        assertThat(jdbc.queryForObject("SELECT creado_en FROM area WHERE id = ?", OffsetDateTime.class, areaId))
                .isEqualTo(creada);
        assertThat(jdbc.queryForObject("SELECT actualizado_en FROM area WHERE id = ?", OffsetDateTime.class, areaId))
                .isAfterOrEqualTo(creada);
    }
}

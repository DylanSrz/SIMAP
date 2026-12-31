package com.simap.core.areas.infrastructure;

import com.simap.core.SoportePostgresTest;
import com.simap.core.areas.application.AreaNoEncontradaException;
import com.simap.core.areas.application.AreaPadreInactivaException;
import com.simap.core.areas.application.AreaPadreNoEncontradaException;
import com.simap.core.areas.application.CodigoAreaDuplicadoException;
import com.simap.core.areas.application.GestionarAreas;
import com.simap.core.areas.application.NombreAreaDuplicadoException;
import com.simap.core.areas.domain.Area;
import com.simap.core.areas.domain.AreaConMotoresActivosException;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

class GestionarAreasTransaccionalTest extends SoportePostgresTest {

    private AnnotationConfigApplicationContext contexto;
    private JdbcTemplate jdbc;
    private TransactionTemplate transaccion;
    private GestionarAreas areas;

    @BeforeEach
    void configuraElModuloSobreUnaBaseAislada() {
        String base = "areas_tx_" + UUID.randomUUID().toString().replace("-", "");
        String url = POSTGRES.getJdbcUrl();
        String rutaBase = "/" + POSTGRES.getDatabaseName();
        var administrador = new JdbcTemplate(new DriverManagerDataSource(
                url.replace(rutaBase, "/postgres"), POSTGRES.getUsername(), POSTGRES.getPassword()));
        administrador.execute("CREATE DATABASE " + base);
        var datos = new DriverManagerDataSource(url.replace(rutaBase, "/" + base),
                POSTGRES.getUsername(), POSTGRES.getPassword());
        var limites = new Properties();
        limites.setProperty("options", "-c lock_timeout=12000 -c statement_timeout=15000");
        datos.setConnectionProperties(limites);
        Flyway.configure().dataSource(datos).load().migrate();

        jdbc = new JdbcTemplate(datos);
        var gestor = new DataSourceTransactionManager(datos);
        transaccion = new TransactionTemplate(gestor);
        transaccion.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);

        contexto = new AnnotationConfigApplicationContext();
        contexto.registerBean(JdbcTemplate.class, () -> jdbc);
        contexto.registerBean(DataSourceTransactionManager.class, () -> gestor);
        contexto.scan("com.simap.core.areas");
        contexto.refresh();
        areas = contexto.getBean(GestionarAreas.class);
    }

    @AfterEach
    void cierraElContexto() {
        if (contexto != null) {
            contexto.close();
        }
    }

    @Test
    void exponeUnSoloCasoDeUsoYCoordinaLasTresEscrituras() {
        assertThat(contexto.getBeansOfType(GestionarAreas.class)).hasSize(1);
        assertThat(areas).isInstanceOf(GestionarAreasTransaccional.class);

        long areaId = areas.crear("BOD-01", "Bodega", null, null).id();
        assertThat(areas.renombrar(areaId, "Bodega central").nombre()).isEqualTo("Bodega central");
        assertThat(areas.desactivar(areaId).activa()).isFalse();
        assertThat(areas.consultar(areaId).activa()).isFalse();
    }

    @Test
    void conservaLosErroresDeAreaInvalidaEInexistente() {
        assertThatThrownBy(() -> areas.desactivar(0L)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> areas.desactivar(42L)).isInstanceOf(AreaNoEncontradaException.class);
    }

    @Test
    void revierteLaCreacionYElRenombradoSiFallaLaTransaccionExterior() {
        long areaId = crearBodega();

        assertThatThrownBy(() -> transaccion.executeWithoutResult(estado -> {
            areas.crear("PAT-01", "Patio", null, null);
            areas.renombrar(areaId, "Bodega central");
            throw new IllegalStateException("Falla de la operación exterior");
        })).isInstanceOf(IllegalStateException.class).hasMessage("Falla de la operación exterior");

        assertThat(areas.listar()).hasSize(1);
        assertThat(areas.consultar(areaId).nombre()).isEqualTo("Bodega");
    }

    @Test
    void rechazaUnaTransaccionExteriorConAislamientoIncompatible() {
        long areaId = crearBodega();
        var exterior = new TransactionTemplate(transaccion.getTransactionManager());

        assertThatThrownBy(() -> exterior.executeWithoutResult(estado -> {
            jdbc.execute("SET TRANSACTION ISOLATION LEVEL REPEATABLE READ");
            areas.desactivar(areaId);
        })).isInstanceOf(IllegalTransactionStateException.class).hasMessageContaining("READ COMMITTED");

        assertThat(areas.consultar(areaId).activa()).isTrue();
    }

    @Test
    void serializaDosDesactivacionesDeLaMismaArea() throws Exception {
        long areaId = crearBodega();

        comprobarContienda(
                () -> assertThat(areas.desactivar(areaId).activa()).isFalse(),
                () -> assertThat(areas.desactivar(areaId).activa()).isFalse(),
                false);

        assertThat(areas.consultar(areaId).activa()).isFalse();
    }

    @Test
    void crearPrimeroUnaSubareaNoImpideDesactivarDespuesSuAncestro() throws Exception {
        long raiz = crearBodega();
        long padre = areas.crear("SAL-01", "Sala", null, raiz).id();

        comprobarContienda(
                () -> areas.crear("ZON-01", "Zona", null, padre),
                () -> assertThat(areas.desactivar(raiz).activa()).isFalse(),
                false);

        assertThat(areas.listar()).extracting(Area::activa).containsExactly(false, true, true);
        assertThat(areas.crear("ZON-02", "Otra zona", null, padre).activa()).isTrue();
    }

    @Test
    void crearEsperaLaDesactivacionDelPadreYRechazaLaSubarea() throws Exception {
        long padre = crearBodega();

        comprobarContienda(
                () -> assertThat(areas.desactivar(padre).activa()).isFalse(),
                () -> assertThatThrownBy(() -> areas.crear("SAL-01", "Sala", null, padre))
                        .isInstanceOf(AreaPadreInactivaException.class),
                false);

        assertThat(areas.listar()).extracting(Area::id).containsExactly(padre);
    }

    @Test
    void conservaElErrorDePadreInexistente() {
        assertThatThrownBy(() -> areas.crear("SAL-01", "Sala", null, 42L))
                .isInstanceOf(AreaPadreNoEncontradaException.class);
    }

    @Test
    void conservaLaReservaDeNombreYCodigoAlDesactivar() {
        areas.desactivar(crearBodega());

        assertThatThrownBy(() -> areas.crear("OTRA", "BODEGA", null, null))
                .isInstanceOf(NombreAreaDuplicadoException.class);
        assertThatThrownBy(() -> areas.crear("BOD-01", "Otra bodega", null, null))
                .isInstanceOf(CodigoAreaDuplicadoException.class);
    }

    @Test
    void laDesactivacionCuentaElMotorDescendienteConfirmadoDuranteLaEspera() throws Exception {
        long raiz = crearBodega();
        long hija = areas.crear("SAL-01", "Sala", null, raiz).id();

        comprobarContienda(
                () -> assertThat(registrarMotorSiLaRamaEstaActiva(hija)).isTrue(),
                () -> assertThatThrownBy(() -> areas.desactivar(raiz))
                        .isInstanceOfSatisfying(AreaConMotoresActivosException.class,
                                error -> assertThat(error.cantidadMotoresActivos()).isEqualTo(1L)),
                false);

        assertThat(areas.consultar(raiz).activa()).isTrue();
        assertThat(contarMotores(hija)).isEqualTo(1L);
        // La excepción libera el bloqueo y permite desactivar tras retirar el motor del recuento.
        jdbc.update("UPDATE maquina SET estado = 'FUERA_DE_SERVICIO' WHERE area_id = ?", hija);
        assertThat(areas.desactivar(raiz).activa()).isFalse();
        assertThat(areas.consultar(hija).activa()).isTrue();
    }

    @Test
    void elRegistroQueEsperaRechazaElMotorSiUnAncestroQuedoInactivo() throws Exception {
        long raiz = crearBodega();
        long hija = areas.crear("SAL-01", "Sala", null, raiz).id();

        comprobarContienda(
                () -> assertThat(areas.desactivar(raiz).activa()).isFalse(),
                () -> transaccion.executeWithoutResult(estado ->
                        assertThat(registrarMotorSiLaRamaEstaActiva(hija)).isFalse()),
                false);

        assertThat(areas.consultar(raiz).activa()).isFalse();
        assertThat(areas.consultar(hija).activa()).isTrue();
        assertThat(contarMotores(hija)).isZero();
    }

    @Test
    void laReversionDeLaBajaLiberaElBloqueoYElRegistroVeElAreaActiva() throws Exception {
        long areaId = crearBodega();

        comprobarContienda(
                () -> assertThat(areas.desactivar(areaId).activa()).isFalse(),
                () -> transaccion.executeWithoutResult(estado ->
                        assertThat(registrarMotorSiLaRamaEstaActiva(areaId)).isTrue()),
                true);

        assertThat(areas.consultar(areaId).activa()).isTrue();
        assertThat(contarMotores(areaId)).isEqualTo(1L);
    }

    private void comprobarContienda(Runnable primera, Runnable segunda, boolean revertir) throws Exception {
        var ejecutor = Executors.newSingleThreadExecutor();
        try {
            var espera = transaccion.execute(estado -> {
                primera.run();
                int bloqueador = jdbc.queryForObject("SELECT pg_backend_pid()", Integer.class);
                var pendiente = ejecutor.submit(segunda);
                // PostgreSQL confirma que la otra conexión espera por la primera antes de finalizarla.
                await().atMost(Duration.ofSeconds(8)).until(() -> jdbc.queryForObject("""
                        SELECT EXISTS (
                            SELECT 1 FROM pg_stat_activity
                            WHERE datname = current_database() AND ? = ANY(pg_blocking_pids(pid))
                        )
                        """, Boolean.class, bloqueador));
                if (revertir) {
                    estado.setRollbackOnly();
                }
                return pendiente;
            });
            espera.get(10, TimeUnit.SECONDS);
        } finally {
            ejecutor.shutdownNow();
            assertThat(ejecutor.awaitTermination(17, TimeUnit.SECONDS)).isTrue();
        }
    }

    private long crearBodega() {
        return areas.crear("BOD-01", "Bodega", null, null).id();
    }

    private boolean registrarMotorSiLaRamaEstaActiva(long areaId) {
        // Simula el bloqueo y la validación que deberá adoptar la HU de motores.
        var areasBloqueadas = jdbc.queryForList("""
                WITH RECURSIVE rama(id, area_padre_id) AS (
                    SELECT id, area_padre_id FROM area WHERE id = ?
                    UNION
                    SELECT p.id, p.area_padre_id FROM area p JOIN rama r ON p.id = r.area_padre_id
                )
                SELECT a.id FROM area a JOIN rama r ON a.id = r.id
                ORDER BY a.id FOR UPDATE OF a
                """, Long.class, areaId);
        if (areasBloqueadas.stream().anyMatch(id -> !areas.consultar(id).activa())) {
            return false;
        }
        int insertadas = jdbc.update("""
                INSERT INTO maquina (area_id, tipo_maquina_id, codigo_interno, nombre, estado)
                SELECT ?, id, 'MOT-01', 'Motor de prueba', 'ACTIVA'
                FROM tipo_maquina WHERE codigo = 'MOTOR_ELECTRICO'
                """, areaId);
        assertThat(insertadas).isEqualTo(1);
        return true;
    }

    private long contarMotores(long areaId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM maquina WHERE area_id = ?", Long.class, areaId);
    }
}

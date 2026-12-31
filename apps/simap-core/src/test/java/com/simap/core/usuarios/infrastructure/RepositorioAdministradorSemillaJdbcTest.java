package com.simap.core.usuarios.infrastructure;

import com.simap.core.usuarios.application.RepositorioAdministradorSemilla;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementSetter;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@Testcontainers
// Usamos un aislamiento distinto para detectar si el adaptador deja de aplicar READ COMMITTED.
@JdbcTest(properties = {
        "spring.datasource.hikari.transaction-isolation=TRANSACTION_REPEATABLE_READ",
        "spring.datasource.hikari.connection-init-sql=SET lock_timeout = '15s'"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import(RepositorioAdministradorSemillaJdbc.class)
class RepositorioAdministradorSemillaJdbcTest {

    // Las pruebas confirman transacciones y alteran el catálogo de roles en una base exclusiva.
    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    private static final String NOMBRE = "María D'Ávila";
    private static final String CORREO = "maria@example.org";
    private static final String HASH = "hash-ficticio";

    @Autowired
    private RepositorioAdministradorSemilla repositorio;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TransactionTemplate transaccion;

    @AfterEach
    void limpiarUsuarios() {
        jdbc.update("DELETE FROM usuario");
    }

    @Test
    void elRolPorSiSoloNoCuentaComoAdministrador() {
        assertThat(repositorio.existeAdministrador()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"08001", "42501"})
    void conservaSoloElSqlStateDelFalloDeConsulta(String estado) {
        assertThatThrownBy(() -> repositorioConFalloDeConsulta(estado).existeAdministrador())
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("No se pudo consultar la existencia de administradores (SQLState " + estado + ")")
                .hasNoCause();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"08001 con detalle sensible", "abcde"})
    void omiteUnSqlStateAusenteOConFormatoInvalido(String estado) {
        assertThatThrownBy(() -> repositorioConFalloDeConsulta(estado).existeAdministrador())
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("No se pudo consultar la existencia de administradores")
                .hasNoCause();
    }

    @ParameterizedTest
    @CsvSource(value = {"55P03, ' (SQLState 55P03)'", ", ''", "'55P03 con detalle sensible', ''"})
    void sanitizaElFalloAlBloquearElRol(String estado, String diagnosticoEsperado) {
        var jdbcSimulado = mock(JdbcTemplate.class);
        var gestor = gestorConTransaccion();
        when(jdbcSimulado.queryForObject(contains("FOR UPDATE"), eq(Long.class), eq("ADMINISTRADOR")))
                .thenThrow(falloJdbc(estado));
        var adaptador = new RepositorioAdministradorSemillaJdbc(jdbcSimulado, gestor);

        assertThatThrownBy(() -> adaptador.crearActivoSiNoExiste(NOMBRE, CORREO, HASH))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("No se pudo completar la creación del administrador semilla" + diagnosticoEsperado)
                .hasNoCause();
        verify(gestor).rollback(any());
    }

    @Test
    void conservaElSqlStateSiLaInsercionFallaPorPermisosInsuficientes() {
        var jdbcSimulado = mock(JdbcTemplate.class);
        var gestor = gestorConTransaccion();
        when(jdbcSimulado.queryForObject(contains("FOR UPDATE"), eq(Long.class), eq("ADMINISTRADOR")))
                .thenReturn(1L);
        when(jdbcSimulado.queryForObject(contains("SELECT EXISTS"), eq(Boolean.class), eq("ADMINISTRADOR")))
                .thenReturn(false);
        when(jdbcSimulado.update(contains("INSERT INTO usuario"), any(PreparedStatementSetter.class)))
                .thenThrow(falloJdbc("42501"));
        var adaptador = new RepositorioAdministradorSemillaJdbc(jdbcSimulado, gestor);

        assertThatThrownBy(() -> adaptador.crearActivoSiNoExiste(NOMBRE, CORREO, HASH))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("No se pudo completar la creación del administrador semilla (SQLState 42501)")
                .hasNoCause();
        verify(gestor).rollback(any());
    }

    @Test
    void conservaElSqlStateSiFallaLaConfirmacionDeLaTransaccion() {
        var jdbcSimulado = mock(JdbcTemplate.class);
        var gestor = gestorConTransaccion();
        when(jdbcSimulado.queryForObject(contains("FOR UPDATE"), eq(Long.class), eq("ADMINISTRADOR")))
                .thenReturn(1L);
        when(jdbcSimulado.queryForObject(contains("SELECT EXISTS"), eq(Boolean.class), eq("ADMINISTRADOR")))
                .thenReturn(true);
        doThrow(new TransactionSystemException("detalle sensible de confirmación", falloJdbc("08006")))
                .when(gestor).commit(any());
        var adaptador = new RepositorioAdministradorSemillaJdbc(jdbcSimulado, gestor);

        assertThatThrownBy(() -> adaptador.crearActivoSiNoExiste(NOMBRE, CORREO, HASH))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("No se pudo completar la transacción del administrador semilla (SQLState 08006)")
                .hasNoCause();
    }

    @Test
    void conservaUnSoloSqlStateSiFallaLaConsultaBajoElBloqueo() {
        var jdbcSimulado = mock(JdbcTemplate.class);
        var gestor = gestorConTransaccion();
        when(jdbcSimulado.queryForObject(contains("FOR UPDATE"), eq(Long.class), eq("ADMINISTRADOR")))
                .thenReturn(1L);
        when(jdbcSimulado.queryForObject(contains("SELECT EXISTS"), eq(Boolean.class), eq("ADMINISTRADOR")))
                .thenThrow(falloJdbc("42501"));
        var adaptador = new RepositorioAdministradorSemillaJdbc(jdbcSimulado, gestor);

        assertThatThrownBy(() -> adaptador.crearActivoSiNoExiste(NOMBRE, CORREO, HASH))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("No se pudo consultar la existencia de administradores (SQLState 42501)")
                .hasNoCause();
        verify(gestor).rollback(any());
    }

    private static PlatformTransactionManager gestorConTransaccion() {
        var gestor = mock(PlatformTransactionManager.class);
        when(gestor.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        return gestor;
    }

    private static RepositorioAdministradorSemillaJdbc repositorioConFalloDeConsulta(String estado) {
        var jdbcSimulado = mock(JdbcTemplate.class);
        when(jdbcSimulado.queryForObject(anyString(), eq(Boolean.class), eq("ADMINISTRADOR")))
                .thenThrow(falloJdbc(estado));
        return new RepositorioAdministradorSemillaJdbc(jdbcSimulado, mock(PlatformTransactionManager.class));
    }

    private static DataAccessResourceFailureException falloJdbc(String estado) {
        var falloDeRed = new IllegalStateException("host y credenciales ficticias de conexión");
        var falloSql = new SQLException("detalle sensible del controlador", estado, falloDeRed);
        return new DataAccessResourceFailureException("datos sensibles de JDBC", falloSql);
    }

    @Test
    void reconoceAlAdministradorInactivoConOtroCorreoYConservaSusDatos() {
        insertarUsuarioInactivo("ADMINISTRADOR", "otro@example.org");
        var original = jdbc.queryForMap("SELECT * FROM usuario");

        assertThat(repositorio.existeAdministrador()).isTrue();
        repositorio.crearActivoSiNoExiste(NOMBRE, CORREO, HASH);

        assertThat(jdbc.queryForMap("SELECT * FROM usuario")).isEqualTo(original);
    }

    @Test
    void creaAlAdministradorActivoConElHashYLaFechaDeActivacion() {
        repositorio.crearActivoSiNoExiste(NOMBRE, CORREO, HASH);

        assertThat(repositorio.existeAdministrador()).isTrue();
        var usuario = jdbc.queryForMap("""
                SELECT r.nombre AS rol, u.nombre_completo, u.correo, u.contrasena_hash, u.activo, u.activado_en
                FROM usuario u JOIN rol r ON r.id = u.rol_id
                """);
        assertThat(usuario).containsEntry("rol", "ADMINISTRADOR")
                .containsEntry("nombre_completo", NOMBRE)
                .containsEntry("correo", CORREO)
                .containsEntry("contrasena_hash", HASH)
                .containsEntry("activo", true);
        assertThat(usuario.get("activado_en")).isNotNull();
    }

    @Test
    void unaSegundaCreacionConservaLaFilaOriginal() {
        repositorio.crearActivoSiNoExiste(NOMBRE, CORREO, HASH);
        var original = jdbc.queryForMap("SELECT * FROM usuario");

        repositorio.crearActivoSiNoExiste("Otra persona", "otro@example.org", "otro-hash");

        assertThat(jdbc.queryForMap("SELECT * FROM usuario")).isEqualTo(original);
    }

    @Test
    void fallaSiFaltaElRolAdministrador() {
        jdbc.update("UPDATE rol SET nombre = 'ROL_TEMPORAL' WHERE nombre = 'ADMINISTRADOR'");
        try {
            assertThatThrownBy(() -> repositorio.crearActivoSiNoExiste(NOMBRE, CORREO, HASH))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Falta el rol ADMINISTRADOR")
                    .hasNoCause();
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM usuario", Long.class)).isZero();
        } finally {
            jdbc.update("UPDATE rol SET nombre = 'ADMINISTRADOR' WHERE nombre = 'ROL_TEMPORAL'");
        }
    }

    @Test
    void propagaElConflictoDeCorreoSinExponerLosDatosNiModificarAlOperador() {
        insertarUsuarioInactivo("OPERADOR", CORREO);
        var original = jdbc.queryForMap("SELECT * FROM usuario");

        assertThat(repositorio.existeAdministrador()).isFalse();
        assertThatThrownBy(() -> repositorio.crearActivoSiNoExiste(NOMBRE, CORREO, HASH))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("No se pudo crear el administrador semilla: SIMAP_ADMIN_EMAIL ya pertenece a otro usuario")
                .hasMessageNotContaining(CORREO)
                .hasMessageNotContaining(HASH)
                .hasNoCause();

        assertThat(jdbc.queryForMap("SELECT * FROM usuario")).isEqualTo(original);
    }

    @Test
    void conservaElErrorGenericoParaUnaClaveUnicaAjenaAlCorreo() {
        insertarUsuarioInactivo("OPERADOR", CORREO);
        var original = jdbc.queryForMap("SELECT * FROM usuario");
        // El índice de prueba fuerza una colisión ajena al correo sin modificar las migraciones.
        jdbc.execute("CREATE UNIQUE INDEX usuario_nombre_prueba ON usuario (nombre_completo)");
        try {
            assertThatThrownBy(() -> repositorio.crearActivoSiNoExiste("Usuario existente", "otro@example.org", HASH))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("Conflicto de clave única al crear el administrador semilla (SQLState 23505)")
                    .hasNoCause();

            assertThat(jdbc.queryForMap("SELECT * FROM usuario")).isEqualTo(original);
        } finally {
            jdbc.execute("DROP INDEX usuario_nombre_prueba");
        }
    }

    @Test
    void dosArranquesConCorreosDistintosCreanUnSoloAdministrador() throws Exception {
        var ejecutor = Executors.newFixedThreadPool(2);
        try {
            var operaciones = transaccion.execute(estado -> {
                // SHARE permite leer y detiene el primer INSERT mientras el otro arranque espera por el rol.
                jdbc.execute("LOCK TABLE usuario IN SHARE MODE");
                var primera = ejecutor.submit(() -> repositorio.crearActivoSiNoExiste(NOMBRE, CORREO, HASH));
                var segunda = ejecutor.submit(() ->
                        repositorio.crearActivoSiNoExiste("Otra persona", "otro@example.org", "otro-hash"));

                // La cadena de bloqueos confirma que ambas conexiones están compitiendo antes de liberar la tabla.
                await().atMost(Duration.ofSeconds(8)).until(this::hayDosArranquesEnEspera);
                return List.of(primera, segunda);
            });

            for (var operacion : operaciones) {
                operacion.get(10, TimeUnit.SECONDS);
            }
        } finally {
            ejecutor.shutdownNow();
            assertThat(ejecutor.awaitTermination(20, TimeUnit.SECONDS)).isTrue();
        }

        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM usuario u
                JOIN rol r ON r.id = u.rol_id
                WHERE r.nombre = 'ADMINISTRADOR'
                """, Long.class)).isEqualTo(1L);
        assertThat(jdbc.queryForObject("SELECT correo FROM usuario", String.class))
                .isIn(CORREO, "otro@example.org");
        assertThat(repositorio.existeAdministrador()).isTrue();
    }

    private boolean hayDosArranquesEnEspera() {
        return jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM pg_locks insercion
                    JOIN pg_stat_activity espera ON insercion.pid = ANY(pg_blocking_pids(espera.pid))
                    WHERE insercion.relation = 'usuario'::regclass
                      AND insercion.mode = 'RowExclusiveLock' AND NOT insercion.granted
                      AND espera.datname = current_database()
                )
                """, Boolean.class);
    }

    private void insertarUsuarioInactivo(String rol, String correo) {
        jdbc.update("""
                INSERT INTO usuario (rol_id, nombre_completo, correo, activo)
                SELECT id, 'Usuario existente', ?, FALSE FROM rol WHERE nombre = ?
                """, correo, rol);
    }
}

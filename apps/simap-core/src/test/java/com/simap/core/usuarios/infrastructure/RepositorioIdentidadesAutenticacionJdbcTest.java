package com.simap.core.usuarios.infrastructure;

import com.simap.core.usuarios.application.RepositorioIdentidadesAutenticacion;
import com.simap.core.usuarios.application.RepositorioIdentidadesAutenticacion.Resultado;
import com.simap.core.usuarios.domain.IdentidadAutenticable;
import com.simap.core.usuarios.domain.NormalizacionCorreo;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentMatchers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementSetter;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.support.SqlArrayValue;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import(RepositorioIdentidadesAutenticacionJdbc.class)
class RepositorioIdentidadesAutenticacionJdbcTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    private static final String CORREO = "usuario@example.org";
    private static final String HASH_FICTICIO = "hash-de-prueba";
    private static final String ROL_PRUEBA = "AUTENTICACION_PRUEBA";

    private final List<Long> usuariosDePrueba = new ArrayList<>();
    private Long rolDePrueba;

    @Autowired
    private RepositorioIdentidadesAutenticacion repositorio;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager gestor;

    @AfterEach
    void limpiarDatosDePrueba() {
        if (!usuariosDePrueba.isEmpty()) {
            jdbc.update("DELETE FROM usuario WHERE id = ANY (?)",
                    new SqlArrayValue("bigint", usuariosDePrueba.toArray()));
        }
        if (rolDePrueba != null) {
            jdbc.update("DELETE FROM rol WHERE id = ?", rolDePrueba);
        }
    }

    @Test
    void devuelveInexistenteParaCorreoAusenteODesconocido() {
        insertarUsuario("otro@example.org", idRol("OPERADOR"), true, HASH_FICTICIO);

        assertThat(repositorio.buscarPorCorreoNormalizado(null)).isInstanceOf(Resultado.Inexistente.class);
        assertThat(buscar(CORREO)).isInstanceOf(Resultado.Inexistente.class);
    }

    @Test
    void obtieneUnaIdentidadConLosPermisosAsignadosAunqueHayaVariasFilas() {
        long rol = insertarRol(true);
        asignarPermiso(rol, "MAQUINA_VER");
        asignarPermiso(rol, "ANOMALIA_REPORTAR");
        long usuario = insertarUsuario("Usuario@Example.org", rol, true, HASH_FICTICIO);

        assertThat(buscar("USUARIO@EXAMPLE.ORG"))
                .isEqualTo(new Resultado.Unica(new IdentidadAutenticable(
                        usuario, true, true, HASH_FICTICIO, Set.of("MAQUINA_VER", "ANOMALIA_REPORTAR"))));
    }

    @Test
    void devuelveSoloLasAsignacionesPersistidasDelAdministrador() {
        long rol = idRol("ADMINISTRADOR");
        insertarUsuario(CORREO, rol, true, HASH_FICTICIO);

        assertThat(identidad(buscar(CORREO)).permisos()).containsExactlyInAnyOrder(
                "USUARIO_GESTIONAR", "ROL_GESTIONAR", "AREA_GESTIONAR", "MAQUINA_GESTIONAR",
                "DOCUMENTO_GESTIONAR", "ORDEN_CREAR", "ANOMALIA_REPORTAR", "ANOMALIA_REVISAR",
                "MAQUINA_VER", "DASHBOARD_VER", "AUDITORIA_VER");
    }

    @Test
    void conservaLaIdentidadDeUnUsuarioInactivoConHashAusenteYRolSinPermisos() {
        long usuario = insertarUsuario(CORREO, insertarRol(true), false, null);

        assertThat(buscar(CORREO))
                .isEqualTo(new Resultado.Unica(new IdentidadAutenticable(usuario, false, true, null, Set.of())));
    }

    @Test
    void recuperaElEstadoInactivoDelRolYLasAsignacionesPersistidas() {
        long rol = insertarRol(false);
        asignarPermiso(rol, "MAQUINA_VER");
        long usuario = insertarUsuario(CORREO, rol, true, HASH_FICTICIO);

        assertThat(buscar(CORREO))
                .isEqualTo(new Resultado.Unica(new IdentidadAutenticable(
                        usuario, true, false, HASH_FICTICIO, Set.of("MAQUINA_VER"))));
    }

    @ParameterizedTest
    @CsvSource({
            "usuario@example.org, USUARIO@example.org",
            "i\u0307@example.org, İ@example.org",
            "ος@example.org, ΟΣ@example.org"
    })
    void detectaAmbiguedadAunqueUnaVarianteCoincidaExactamenteYLaOtraEsteInactiva(
            String correoCanonico, String variante) {
        long rol = idRol("OPERADOR");
        insertarUsuario(correoCanonico, rol, true, HASH_FICTICIO);
        insertarUsuario(variante, rol, false, null);

        assertThat(buscar(correoCanonico)).isInstanceOf(Resultado.Ambigua.class);
        assertThat(buscar(variante)).isInstanceOf(Resultado.Ambigua.class);
    }

    @Test
    void aplicaLasReglasUnicodeDeJavaAunqueLowerConColacionCDifiera() {
        String historico = "İ@example.org";
        String canonico = "i\u0307@example.org";
        assertThat(jdbc.queryForObject("SELECT lower(CAST(? AS text) COLLATE \"C\")", String.class, historico))
                .isNotEqualTo(canonico);
        long usuario = insertarUsuario(historico, idRol("OPERADOR"), true, HASH_FICTICIO);

        assertThat(identidad(buscar(canonico)).usuarioId()).isEqualTo(usuario);
    }

    @Test
    void distingueFormasUnicodeQueElNormalizadorDeJavaNoUnifica() {
        long rol = idRol("OPERADOR");
        long compuesto = insertarUsuario("café@example.org", rol, true, HASH_FICTICIO);
        long descompuesto = insertarUsuario("cafe\u0301@example.org", rol, true, HASH_FICTICIO);

        assertThat(identidad(buscar("CAFÉ@example.org")).usuarioId()).isEqualTo(compuesto);
        assertThat(identidad(buscar("CAFE\u0301@example.org")).usuarioId()).isEqualTo(descompuesto);
    }

    @Test
    void recorreVariosLotesAntesDeConcluirQueUnaIdentidadEsUnicaOInexistente() {
        long rol = idRol("OPERADOR");
        usuariosDePrueba.addAll(jdbc.queryForList("""
                INSERT INTO usuario (rol_id, nombre_completo, correo)
                SELECT ?, 'Usuario de prueba', 'lote-' || serie || '@example.org'
                FROM generate_series(1, 2000) AS serie
                RETURNING id
                """, Long.class, rol));
        long usuario = insertarUsuario("Usuario@Example.org", rol, true, HASH_FICTICIO);

        assertThat(identidad(buscar(CORREO)).usuarioId()).isEqualTo(usuario);
        assertThat(buscar("ausente@example.org")).isInstanceOf(Resultado.Inexistente.class);
    }

    @Test
    void conservaLosPermisosDeLaInstantaneaSiOtraTransaccionLosCambiaEntreLasConsultas() {
        long rol = insertarRol(true);
        asignarPermiso(rol, "MAQUINA_VER");
        insertarUsuario(CORREO, rol, true, HASH_FICTICIO);
        var escritura = new TransactionTemplate(gestor);
        escritura.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        JdbcTemplate jdbcCoordinado = spy(jdbc);
        doAnswer(invocacion -> {
            Object candidatos = invocacion.callRealMethod();
            // La otra conexión confirma el cambio después de leer el correo y antes de cargar los permisos.
            escritura.executeWithoutResult(estado -> {
                jdbc.update("DELETE FROM rol_permiso WHERE rol_id = ?", rol);
                asignarPermiso(rol, "ANOMALIA_REPORTAR");
            });
            return candidatos;
        }).when(jdbcCoordinado).query(eq("SELECT id, correo FROM usuario"), any(PreparedStatementSetter.class),
                ArgumentMatchers.<ResultSetExtractor<?>>any());
        var repositorioCoordinado = new RepositorioIdentidadesAutenticacionJdbc(jdbcCoordinado, gestor);

        assertThat(identidad(repositorioCoordinado.buscarPorCorreoNormalizado(CORREO)).permisos())
                .containsExactly("MAQUINA_VER");
        assertThat(identidad(buscar(CORREO)).permisos()).containsExactly("ANOMALIA_REPORTAR");
    }

    @Test
    void propagaUnFalloOperativoSinLosDetallesDelAdaptador(CapturedOutput salida) {
        JdbcTemplate jdbcConFallo = mock(JdbcTemplate.class);
        when(jdbcConFallo.query(anyString(), any(PreparedStatementSetter.class),
                ArgumentMatchers.<ResultSetExtractor<?>>any()))
                .thenThrow(new DataAccessResourceFailureException("detalle interno de prueba",
                        new SQLException("causa interna de prueba", "42501")));
        var repositorioConFallo = new RepositorioIdentidadesAutenticacionJdbc(jdbcConFallo, gestor);

        assertThatThrownBy(() -> repositorioConFallo.buscarPorCorreoNormalizado(CORREO))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("No se pudo consultar la identidad para autenticación")
                .hasNoCause();
        assertThat(salida.getAll()).contains("Fallo JDBC al consultar la identidad y los permisos (SQLState 42501)")
                .doesNotContain("detalle interno de prueba", "causa interna de prueba", CORREO);
    }

    @Test
    void registraElFalloAlConfirmarLaTransaccionSinExponerLaCausa(CapturedOutput salida) {
        var gestorConFallo = mock(PlatformTransactionManager.class);
        when(gestorConFallo.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        doThrow(new TransactionSystemException("detalle interno de confirmación",
                new SQLException("causa interna de confirmación", "08006")))
                .when(gestorConFallo).commit(any());
        var jdbcSinFilas = mock(JdbcTemplate.class);
        doReturn(List.of()).when(jdbcSinFilas).query(anyString(), any(PreparedStatementSetter.class),
                ArgumentMatchers.<ResultSetExtractor<?>>any());

        assertThatThrownBy(() -> new RepositorioIdentidadesAutenticacionJdbc(jdbcSinFilas, gestorConFallo)
                .buscarPorCorreoNormalizado(CORREO))
                .isExactlyInstanceOf(IllegalStateException.class)
                .hasMessage("No se pudo consultar la identidad para autenticación")
                .hasNoCause();
        assertThat(salida.getAll()).contains("Fallo JDBC al gestionar la transacción de autenticación (SQLState 08006)")
                .doesNotContain("detalle interno de confirmación", "causa interna de confirmación", CORREO);
    }

    @Test
    void omiteUnSqlStateQueContieneTextoAjenoAlCodigo(CapturedOutput salida) {
        var gestorConFallo = mock(PlatformTransactionManager.class);
        when(gestorConFallo.getTransaction(any())).thenThrow(new TransactionSystemException("detalle interno",
                new SQLException("causa interna", "08006 dato sensible")));
        var repo = new RepositorioIdentidadesAutenticacionJdbc(jdbc, gestorConFallo);

        assertThatThrownBy(() -> repo.buscarPorCorreoNormalizado(CORREO)).hasNoCause();
        assertThat(salida.getAll()).contains("Fallo JDBC al gestionar la transacción de autenticación")
                .doesNotContain("SQLState", "detalle interno", "causa interna", "dato sensible", CORREO);
    }

    private Resultado buscar(String correo) {
        return repositorio.buscarPorCorreoNormalizado(NormalizacionCorreo.normalizar(correo));
    }

    private static IdentidadAutenticable identidad(Resultado resultado) {
        assertThat(resultado).isInstanceOf(Resultado.Unica.class);
        return ((Resultado.Unica) resultado).identidad();
    }

    private long idRol(String nombre) {
        return jdbc.queryForObject("SELECT id FROM rol WHERE nombre = ?", Long.class, nombre);
    }

    private long insertarRol(boolean activo) {
        rolDePrueba = jdbc.queryForObject("""
                INSERT INTO rol (nombre, descripcion, activo)
                VALUES (?, 'Rol de prueba', ?) RETURNING id
                """, Long.class, ROL_PRUEBA, activo);
        return rolDePrueba;
    }

    private void asignarPermiso(long rol, String codigo) {
        jdbc.update("INSERT INTO rol_permiso SELECT ?, id FROM permiso WHERE codigo = ?", rol, codigo);
    }

    private long insertarUsuario(String correo, long rol, boolean activo, String hash) {
        long usuario = jdbc.queryForObject("""
                INSERT INTO usuario (rol_id, nombre_completo, correo, activo, contrasena_hash)
                VALUES (?, 'Usuario de prueba', ?, ?, ?) RETURNING id
                """, Long.class, rol, correo, activo, hash);
        usuariosDePrueba.add(usuario);
        return usuario;
    }
}

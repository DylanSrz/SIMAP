package com.simap.core.usuarios.infrastructure;

import com.simap.core.usuarios.application.ConsultarUsuariosDeRoles;
import com.simap.core.usuarios.application.EjecutarEscrituraRoles;
import com.simap.core.usuarios.application.GestionarRoles;
import com.simap.core.usuarios.application.NombreRolDuplicadoException;
import com.simap.core.usuarios.application.RepositorioAdministradorSemilla;
import com.simap.core.usuarios.application.RepositorioRoles;
import com.simap.core.usuarios.application.RolConUsuariosAsociadosException;
import com.simap.core.usuarios.application.RolNoEncontradoException;
import com.simap.core.usuarios.application.SinGestorActivoException;
import com.simap.core.usuarios.domain.Permiso;
import com.simap.core.usuarios.domain.Rol;
import com.simap.core.usuarios.domain.RolDeSistemaException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Duration;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static com.simap.core.usuarios.domain.Permiso.ROL_GESTIONAR;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

@Testcontainers
@JdbcTest(properties = {
        "spring.datasource.hikari.transaction-isolation=TRANSACTION_REPEATABLE_READ",
        "spring.datasource.hikari.connection-init-sql=SET lock_timeout = '12s'; SET statement_timeout = '15s'"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({RolesConfiguracion.class, RepositorioRolesJdbc.class, CatalogoPermisosJdbc.class,
        ConsultarUsuariosDeRolesJdbc.class, EjecutarEscrituraRolesJdbc.class, RepositorioAdministradorSemillaJdbc.class})
class GestionarRolesJdbcTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    private static final Set<String> LECTURA = Set.of("MAQUINA_VER");
    private static final Set<String> GESTION = Set.of(ROL_GESTIONAR, "AUDITORIA_VER");

    @Autowired
    private GestionarRoles roles;

    @Autowired
    private RepositorioRoles repositorio;

    @Autowired
    private ConsultarUsuariosDeRoles usuarios;

    @Autowired
    private EjecutarEscrituraRoles escritura;

    @Autowired
    private RepositorioAdministradorSemilla semilla;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager gestor;

    private TransactionTemplate transaccion;

    @BeforeEach
    void prepararBase() {
        transaccion = new TransactionTemplate(gestor);
        transaccion.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        jdbc.update("DELETE FROM usuario");
        jdbc.update("DELETE FROM rol WHERE NOT es_sistema AND NOT es_plantilla");
        semilla.crearActivoSiNoExiste("Administrador", "admin@example.org", "hash-prueba");
    }

    @Test
    void consultaElCatalogoYLasAsignacionesDeV2ConLaSemillaActiva() {
        var permisos = roles.listarPermisos();
        assertThat(permisos).extracting(Permiso::codigo).containsExactly(
                "ANOMALIA_REPORTAR", "ANOMALIA_REVISAR", "AREA_GESTIONAR", "ASISTENTE_USAR", "AUDITORIA_VER",
                "DASHBOARD_VER", "DOCUMENTO_GESTIONAR", "MAQUINA_GESTIONAR", "MAQUINA_VER", "ORDEN_APROBAR",
                "ORDEN_CREAR", "ORDEN_EJECUTAR", "ROL_GESTIONAR", "USUARIO_GESTIONAR");
        assertThat(permisos).contains(new Permiso(ROL_GESTIONAR, "usuarios", "Crear y editar roles y asignarles permisos"));

        var iniciales = roles.listar();
        assertThat(iniciales).extracting(Rol::nombre).containsExactly(
                "ADMINISTRADOR", "SUPERVISOR_MANTENIMIENTO", "TECNICO_MANTENIMIENTO", "OPERADOR");
        assertThat(iniciales.get(0).permisos()).containsExactlyInAnyOrder(
                "USUARIO_GESTIONAR", ROL_GESTIONAR, "AREA_GESTIONAR", "MAQUINA_GESTIONAR", "DOCUMENTO_GESTIONAR",
                "ORDEN_CREAR", "ANOMALIA_REPORTAR", "ANOMALIA_REVISAR", "MAQUINA_VER", "DASHBOARD_VER", "AUDITORIA_VER");
        assertThat(iniciales.get(1).permisos()).containsExactlyInAnyOrder(
                "MAQUINA_GESTIONAR", "DOCUMENTO_GESTIONAR", "ORDEN_CREAR", "ORDEN_APROBAR", "ANOMALIA_REPORTAR",
                "ANOMALIA_REVISAR", "MAQUINA_VER", "ASISTENTE_USAR", "DASHBOARD_VER");
        assertThat(iniciales.get(2).permisos()).containsExactlyInAnyOrder(
                "ORDEN_EJECUTAR", "ANOMALIA_REPORTAR", "MAQUINA_VER", "ASISTENTE_USAR");
        assertThat(iniciales.get(3).permisos()).containsExactlyInAnyOrder(
                "ANOMALIA_REPORTAR", "MAQUINA_VER", "ASISTENTE_USAR", "DASHBOARD_VER");
        assertThat(usuarios.existeUsuarioActivoConPermiso(ROL_GESTIONAR)).isTrue();
    }

    @Test
    void creaEditaConsultaYEliminaElRolConSusAsignaciones() {
        Rol nuevo = roles.crear(" Jefe  de planta ", "Turno A", GESTION);
        assertThat(nuevo).isEqualTo(new Rol(nuevo.id(), "Jefe de planta", "Turno A", false, false, true, GESTION));
        assertThat(roles.consultar(nuevo.id())).isEqualTo(nuevo);

        Rol editado = roles.editar(nuevo.id(), "JEFE DE PLANTA", "Turno B", false, LECTURA);
        assertThat(editado).isEqualTo(new Rol(nuevo.id(), "JEFE DE PLANTA", "Turno B", false, false, false, LECTURA));
        assertThat(roles.listar()).contains(editado);
        assertThat(roles.consultar(nuevo.id())).isEqualTo(editado);
        assertThatThrownBy(() -> roles.crear("Jefe de planta", "", LECTURA))
                .isInstanceOf(NombreRolDuplicadoException.class);

        roles.eliminar(nuevo.id());
        assertThatThrownBy(() -> roles.consultar(nuevo.id())).isInstanceOf(RolNoEncontradoException.class);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM rol_permiso WHERE rol_id = ?", Long.class, nuevo.id()))
                .isZero();
    }

    @Test
    void protegeElSistemaYConservaLasMarcasAlEditarUnaPlantillaSinUsuarios() {
        Rol admin = roles.listar().getFirst();
        assertThat(admin.esSistema()).isTrue();
        assertThat(admin.esPlantilla()).isFalse();
        assertThatThrownBy(() -> roles.editar(admin.id(), "Otro", "", false, LECTURA))
                .isInstanceOf(RolDeSistemaException.class);
        assertThatThrownBy(() -> roles.eliminar(admin.id())).isInstanceOf(RolDeSistemaException.class);
        assertThat(roles.consultar(admin.id())).isEqualTo(admin);

        Rol plantilla = roles.listar().getLast();
        transaccion.executeWithoutResult(estado -> {
            roles.editar(plantilla.id(), "Operador local", "Turno C", true, LECTURA);
            assertThat(roles.consultar(plantilla.id())).isEqualTo(
                    new Rol(plantilla.id(), "Operador local", "Turno C", false, true, true, LECTURA));
            estado.setRollbackOnly();
        });
        assertThat(roles.consultar(plantilla.id())).isEqualTo(plantilla);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void impideEditarUnaPlantillaConUsuariosActivosOInactivos(boolean activo) {
        Rol plantilla = roles.listar().getLast();
        asociarUsuario(plantilla.id(), activo);

        assertThatThrownBy(() -> roles.editar(plantilla.id(), "Operador local", "Turno C", false, LECTURA))
                .isInstanceOf(RolConUsuariosAsociadosException.class);
        assertThat(roles.consultar(plantilla.id())).isEqualTo(plantilla);
    }

    @Test
    void comparaNombresHistoricosConLaMismaClaveUnicodeAlCrearYEditar() {
        jdbc.update("INSERT INTO rol (nombre, descripcion, activo) VALUES (?, '', false)", "  ΟΣ\u00a0  ı ");
        Rol otro = roles.crear("Otro", "", LECTURA);
        assertThatThrownBy(() -> roles.crear("ος I", "", LECTURA)).isInstanceOf(NombreRolDuplicadoException.class);
        assertThatThrownBy(() -> roles.editar(otro.id(), "οσ i", "", true, LECTURA))
                .isInstanceOf(NombreRolDuplicadoException.class);
        assertThat(roles.consultar(otro.id())).isEqualTo(otro);
        assertThat(roles.listar()).filteredOn(rol -> rol.permisos().isEmpty()).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void permiteEditarUnRolPersonalizadoConUsuariosPeroImpideEliminarlo(boolean activo) {
        Rol rol = roles.crear("Operador auxiliar", "", LECTURA);
        asociarUsuario(rol.id(), activo);
        Rol editado = roles.editar(rol.id(), "Operador local", "Turno C", false, GESTION);
        assertThatThrownBy(() -> roles.eliminar(rol.id())).isInstanceOf(RolConUsuariosAsociadosException.class);
        assertThatThrownBy(() -> escritura.ejecutar(() -> {
            repositorio.eliminar(rol.id());
            return null;
        })).isInstanceOf(RolConUsuariosAsociadosException.class).hasCauseInstanceOf(DataIntegrityViolationException.class);
        assertThat(roles.consultar(rol.id())).isEqualTo(
                new Rol(editado.id(), "Operador local", "Turno C", false, false, false, GESTION));
    }

    @Test
    void traduceSoloElConflictoEsperadoDeNombre() {
        assertThatThrownBy(() -> escritura.ejecutar(() -> repositorio.guardarNuevo(
                Rol.crear("OPERADOR", "", LECTURA))))
                .isInstanceOf(NombreRolDuplicadoException.class).hasCauseInstanceOf(DataIntegrityViolationException.class);

        transaccion.executeWithoutResult(estado -> {
            jdbc.execute("CREATE UNIQUE INDEX uq_prueba ON rol (descripcion)");
            assertThatThrownBy(() -> roles.crear("Otro", roles.listar().getFirst().descripcion(), LECTURA))
                    .isInstanceOf(DataIntegrityViolationException.class);
            estado.setRollbackOnly();
        });
    }

    @Test
    void revierteLaEdicionSiSoloPuedeInsertarUnaParteDeLosPermisos() {
        Rol original = roles.crear("Jefe", "Turno A", GESTION);
        Rol cambio = original.editar("Otro", "", false, Set.of("MAQUINA_VER", "INEXISTENTE"));
        assertThatThrownBy(() -> escritura.ejecutar(() -> repositorio.actualizar(cambio)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("catálogo");
        assertThat(roles.consultar(original.id())).isEqualTo(original);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void revierteTodosLosCambiosSiSoloQuedanUsuariosORolesInactivos(boolean conservarActivo) {
        Rol ultimo = roles.crear("Gestor principal", "Original", GESTION);
        Rol inactivo = roles.crear("Gestor inactivo", "", GESTION);
        roles.editar(inactivo.id(), inactivo.nombre(), "", false, GESTION);
        asociarUsuario(inactivo.id(), true);
        jdbc.update("UPDATE usuario SET activo = false WHERE correo = 'admin@example.org'");
        assertThat(usuarios.existeUsuarioActivoConPermiso(ROL_GESTIONAR)).isFalse();
        asociarUsuario(ultimo.id(), true);
        assertThat(usuarios.existeUsuarioActivoConPermiso(ROL_GESTIONAR)).isTrue();

        Set<String> permisos = conservarActivo ? LECTURA : Set.of(ROL_GESTIONAR);
        assertThatThrownBy(() -> roles.editar(ultimo.id(), "Cambio", "Nueva", conservarActivo, permisos))
                .isInstanceOf(SinGestorActivoException.class);

        assertThat(roles.consultar(ultimo.id())).isEqualTo(ultimo);
        assertThat(usuarios.existeUsuarioActivoConPermiso(ROL_GESTIONAR)).isTrue();
    }

    @Test
    void rechazaElAislamientoExteriorQueConservaUnaInstantaneaAnterior() {
        var exterior = new TransactionTemplate(gestor);
        exterior.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        assertThatThrownBy(() -> exterior.executeWithoutResult(estado -> roles.crear("Otro", "", LECTURA)))
                .isInstanceOf(IllegalTransactionStateException.class).hasMessageContaining("READ COMMITTED");
        assertThat(roles.listar()).hasSize(4);
    }

    @Test
    void fallaSinEjecutarElCambioSiFaltaElBloqueoComun() {
        transaccion.executeWithoutResult(estado -> {
            jdbc.update("UPDATE rol SET es_sistema = false WHERE nombre = 'ADMINISTRADOR'");
            assertThatThrownBy(() -> roles.crear("Otro", "", LECTURA))
                    .isInstanceOf(IllegalStateException.class).hasMessageContaining("ADMINISTRADOR");
            assertThat(roles.listar()).hasSize(4);
            estado.setRollbackOnly();
        });
    }

    @Test
    void soloUnaCreacionConcurrenteConNombreEquivalenteSeConfirma() throws Exception {
        comprobarContienda(
                () -> roles.crear("  Jefe\tΣ ", "Primero", GESTION),
                () -> assertThatThrownBy(() -> roles.crear("JEFE\u00a0ς", "Segundo", LECTURA))
                        .isInstanceOf(NombreRolDuplicadoException.class));

        assertThat(roles.listar()).hasSize(5);
        Rol creado = roles.listar().getLast();
        assertThat(creado).isEqualTo(new Rol(creado.id(), "Jefe Σ", "Primero", false, false, true, GESTION));
    }

    @Test
    void alModificarDosGestoresConcurrentementeSeRevierteLaSegundaOperacion() throws Exception {
        Rol primero = roles.crear("Primero", "", GESTION);
        Rol segundo = roles.crear("Segundo", "", GESTION);
        asociarUsuario(primero.id(), true);
        asociarUsuario(segundo.id(), true);
        jdbc.update("UPDATE usuario SET activo = false WHERE correo = 'admin@example.org'");

        comprobarContienda(
                () -> roles.editar(primero.id(), "Lector", "", true, LECTURA),
                () -> assertThatThrownBy(() -> roles.editar(segundo.id(), "Desactivado", "", false, GESTION))
                        .isInstanceOf(SinGestorActivoException.class));

        assertThat(roles.consultar(primero.id())).isEqualTo(primero.editar("Lector", "", true, LECTURA));
        assertThat(roles.consultar(segundo.id())).isEqualTo(segundo);
        assertThat(usuarios.existeUsuarioActivoConPermiso(ROL_GESTIONAR)).isTrue();
    }

    @Test
    void elArranqueConcurrenteEsperaElMismoBloqueoYConservaLaSemilla() throws Exception {
        comprobarContienda(
                () -> roles.crear("Jefe", "", LECTURA),
                () -> semilla.crearActivoSiNoExiste("Otro", "otro@example.org", "hash-prueba"));

        assertThat(jdbc.queryForList("SELECT correo FROM usuario", String.class)).containsExactly("admin@example.org");
        assertThat(roles.listar()).hasSize(5);
    }

    private void comprobarContienda(Runnable primera, Runnable segunda) throws Exception {
        var ejecutor = Executors.newSingleThreadExecutor();
        try {
            var pendiente = transaccion.execute(estado -> {
                primera.run();
                int bloqueador = jdbc.queryForObject("SELECT pg_backend_pid()", Integer.class);
                var otra = ejecutor.submit(segunda);
                // El primer commit espera a que PostgreSQL confirme la contienda entre conexiones.
                await().atMost(Duration.ofSeconds(8)).until(() -> jdbc.queryForObject("""
                        SELECT EXISTS (
                            SELECT 1 FROM pg_locks
                            WHERE NOT granted AND ? = ANY(pg_blocking_pids(pid))
                        )
                        """, Boolean.class, bloqueador));
                return otra;
            });
            pendiente.get(10, TimeUnit.SECONDS);
        } finally {
            ejecutor.shutdownNow();
            assertThat(ejecutor.awaitTermination(17, TimeUnit.SECONDS)).isTrue();
        }
    }

    private void asociarUsuario(long rolId, boolean activo) {
        jdbc.update("""
                INSERT INTO usuario (rol_id, nombre_completo, correo, activo)
                VALUES (?, 'Prueba', ?, ?)
                """, rolId, "usuario" + rolId + "@example.org", activo);
    }
}

package com.simap.core;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class MigracionesFlywayTest extends SoportePostgresTest {

    private static final List<String> TABLAS_PUBLIC = List.of(
            "adjunto",
            "ai_cuota_usuario",
            "ai_usage",
            "alerta_predictiva",
            "area",
            "catalogo_actividad",
            "catalogo_repuesto",
            "causa_falla",
            "clase_aislamiento",
            "componente",
            "construccion_rotor",
            "dispositivo_iot",
            "documento_indice",
            "documento_tecnico",
            "leccion_aprendida",
            "lectura_sensor",
            "maquina",
            "maquina_documento",
            "orden_actividad",
            "orden_historial",
            "orden_mantenimiento",
            "orden_repuesto",
            "orden_servicio_externo",
            "parametro_sistema",
            "permiso",
            "principio_funcionamiento",
            "puntaje_salud",
            "reporte_anomalia",
            "reporte_anomalia_sintoma",
            "rol",
            "rol_permiso",
            "sintoma",
            "sistema_control",
            "tipo_falla",
            "tipo_maquina",
            "token_activacion",
            "usuario"
    );

    @Autowired
    private Flyway flyway;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void aplicaMigracionesV1yV2YValidaHistorial() {
        MigrationInfo[] aplicadas = flyway.info().applied();

        assertThat(aplicadas).hasSize(2);
        assertThat(aplicadas[0].getVersion().getVersion()).isEqualTo("1");
        assertThat(aplicadas[0].getDescription()).isEqualTo("esquema inicial");
        assertThat(aplicadas[1].getVersion().getVersion()).isEqualTo("2");
        assertThat(aplicadas[1].getDescription()).isEqualTo("catalogos y roles");

        flyway.validate();
    }

    @Test
    void creaLas37TablasEnPublicLaTablaDeAuditoriaSusIndicesYForaneas() {
        List<String> tablasPublic = jdbc.queryForList("""
                SELECT table_name
                FROM information_schema.tables
                WHERE table_schema = 'public'
                  AND table_type = 'BASE TABLE'
                  AND table_name <> 'flyway_schema_history'
                ORDER BY table_name
                """, String.class);

        assertThat(tablasPublic).containsExactlyElementsOf(TABLAS_PUBLIC);

        List<String> tablasAuditoria = jdbc.queryForList("""
                SELECT table_name
                FROM information_schema.tables
                WHERE table_schema = 'auditoria'
                  AND table_type = 'BASE TABLE'
                ORDER BY table_name
                """, String.class);

        assertThat(tablasAuditoria).containsExactly("registro_auditoria");

        Integer llavesForaneas = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM information_schema.table_constraints
                WHERE table_schema = 'public'
                  AND constraint_type = 'FOREIGN KEY'
                """, Integer.class);
        assertThat(llavesForaneas).isGreaterThanOrEqualTo(55);

        List<String> indicesClave = jdbc.queryForList("""
                SELECT indexname
                FROM pg_indexes
                WHERE schemaname IN ('public', 'auditoria')
                """, String.class);
        assertThat(indicesClave).contains(
                "idx_usuario_rol",
                "idx_maquina_area",
                "idx_maquina_estado",
                "idx_componente_maquina",
                "idx_orden_maquina_estado",
                "idx_reporte_maquina_estado",
                "idx_lectura_maquina_fecha",
                "idx_lectura_fuera_rango",
                "idx_puntaje_maquina_fecha",
                "idx_alerta_maquina_estado",
                "idx_auditoria_entidad_fecha",
                "idx_auditoria_fecha"
        );
    }

    @Test
    void esquemaAuditoriaEsDeSoloInsercion() {
        int insertadas = jdbc.update("""
                INSERT INTO auditoria.registro_auditoria (entidad, entidad_id, accion, detalle)
                VALUES ('maquina', 1, 'PRUEBA_INSERCION', '{"origen":"test"}'::jsonb)
                """);
        assertThat(insertadas).isEqualTo(1);

        assertThatThrownBy(() -> jdbc.update("""
                UPDATE auditoria.registro_auditoria
                SET accion = 'MODIFICADA'
                WHERE entidad = 'maquina'
                """))
                .isInstanceOf(DataAccessException.class)
                .rootCause()
                .hasMessageContaining("solo inserción");

        assertThatThrownBy(() -> jdbc.update("""
                DELETE FROM auditoria.registro_auditoria
                WHERE entidad = 'maquina'
                """))
                .isInstanceOf(DataAccessException.class)
                .rootCause()
                .hasMessageContaining("solo inserción");

        assertThatThrownBy(() -> jdbc.execute("TRUNCATE TABLE auditoria.registro_auditoria"))
                .isInstanceOf(DataAccessException.class)
                .rootCause()
                .hasMessageContaining("solo inserción");
    }

    @Test
    void siembraRolesPermisosTipoMaquinaYCatalogosIniciales() {
        List<Map<String, Object>> roles = jdbc.queryForList("""
                SELECT nombre, es_sistema, es_plantilla, activo
                FROM rol
                ORDER BY nombre
                """);
        assertThat(roles).hasSize(4);
        assertThat(roles).anySatisfy(rol -> {
            assertThat(rol.get("nombre")).isEqualTo("ADMINISTRADOR");
            assertThat(rol.get("es_sistema")).isEqualTo(true);
            assertThat(rol.get("es_plantilla")).isEqualTo(false);
        });
        assertThat(roles).filteredOn(rol -> !rol.get("nombre").equals("ADMINISTRADOR"))
                .allSatisfy(rol -> {
                    assertThat(rol.get("es_sistema")).isEqualTo(false);
                    assertThat(rol.get("es_plantilla")).isEqualTo(true);
                });

        Integer totalPermisos = jdbc.queryForObject("SELECT COUNT(*) FROM permiso", Integer.class);
        assertThat(totalPermisos).isEqualTo(14);

        Integer permisosAdmin = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM rol_permiso rp
                JOIN rol r ON r.id = rp.rol_id
                WHERE r.nombre = 'ADMINISTRADOR'
                """, Integer.class);
        assertThat(permisosAdmin).isEqualTo(11);

        List<String> tiposMaquina = jdbc.queryForList("SELECT codigo FROM tipo_maquina", String.class);
        assertThat(tiposMaquina).containsExactly("MOTOR_ELECTRICO");

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM clase_aislamiento", Integer.class)).isEqualTo(6);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM principio_funcionamiento", Integer.class)).isEqualTo(8);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM construccion_rotor", Integer.class)).isEqualTo(6);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sistema_control", Integer.class)).isEqualTo(5);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM parametro_sistema", Integer.class)).isEqualTo(9);
    }

    @Test
    void siembraUsuarioAdministradorConContrasenaHasheadaEnBcrypt() {
        Map<String, Object> admin = jdbc.queryForMap("""
                SELECT u.nombre_completo, u.correo, u.contrasena_hash, u.activo, u.activado_en, r.nombre AS rol
                FROM usuario u
                JOIN rol r ON r.id = u.rol_id
                WHERE u.correo = ?
                """, ADMIN_CORREO_PRUEBA);

        assertThat(admin.get("nombre_completo")).isEqualTo(ADMIN_NOMBRE_PRUEBA);
        assertThat(admin.get("rol")).isEqualTo("ADMINISTRADOR");
        assertThat(admin.get("activo")).isEqualTo(true);
        assertThat(admin.get("activado_en")).isNotNull();

        String hash = (String) admin.get("contrasena_hash");
        assertThat(hash)
                .isNotEqualTo(ADMIN_PASSWORD_PRUEBA)
                .startsWith("$2a$10$");

        Boolean coincideCorrecta = jdbc.queryForObject(
                "SELECT crypt(?, contrasena_hash) = contrasena_hash FROM usuario WHERE correo = ?",
                Boolean.class,
                ADMIN_PASSWORD_PRUEBA,
                ADMIN_CORREO_PRUEBA
        );
        Boolean coincideIncorrecta = jdbc.queryForObject(
                "SELECT crypt(?, contrasena_hash) = contrasena_hash FROM usuario WHERE correo = ?",
                Boolean.class,
                "contrasena-incorrecta",
                ADMIN_CORREO_PRUEBA
        );
        assertThat(coincideCorrecta).isTrue();
        assertThat(coincideIncorrecta).isFalse();
    }

    @Test
    void rechazaMigracionV2SiContrasenaAdminNoCumpleLongitudMinima() throws Exception {
        String dbTemporal = "simap_pwd_invalida";
        try (Connection conn = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement st = conn.createStatement()) {
            st.execute("CREATE DATABASE " + dbTemporal);
        }

        String urlTemporal = POSTGRES.getJdbcUrl().replace("/simap", "/" + dbTemporal);
        try {
            Flyway flywayTemporal = Flyway.configure()
                    .dataSource(urlTemporal, POSTGRES.getUsername(), POSTGRES.getPassword())
                    .locations("classpath:db/migration")
                    .defaultSchema("public")
                    .placeholders(Map.of(
                            "admin_nombre", ADMIN_NOMBRE_PRUEBA,
                            "admin_correo", ADMIN_CORREO_PRUEBA,
                            "admin_password", "corta"
                    ))
                    .load();

            assertThatThrownBy(flywayTemporal::migrate)
                    .isInstanceOf(FlywayException.class)
                    .hasMessageContaining("SIMAP_ADMIN_PASSWORD");
        } finally {
            try (Connection conn = DriverManager.getConnection(
                    POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
                 Statement st = conn.createStatement()) {
                st.execute("DROP DATABASE IF EXISTS " + dbTemporal + " WITH (FORCE)");
            }
        }
    }

    @Test
    void mantieneValidacionDeFlywayAlReiniciarConOtroValorDePlaceholder() {
        Flyway reinicio = Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .defaultSchema("public")
                .placeholders(Map.of(
                        "admin_nombre", ADMIN_NOMBRE_PRUEBA,
                        "admin_correo", ADMIN_CORREO_PRUEBA,
                        "admin_password", "OtraClaveDiferente#2027!"
                ))
                .load();

        reinicio.validate();
    }
}

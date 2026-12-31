package com.simap.core.usuarios.infrastructure;

import com.simap.core.SimapCoreApplication;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.availability.ApplicationAvailability;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.core.env.StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME;

@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
class AdministradorSemillaArranqueIntegracionTest {

    private static final String SECRETO_JWT_PRUEBA =
            Base64.getEncoder().encodeToString(new SecureRandom().generateSeed(32));

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    private static final String NOMBRE = "María D'Ávila";
    private static final String CORREO = "semilla@example.invalid";
    private static final String CORREO_CON_MAYUSCULAS = "Semilla@EXAMPLE.invalid";
    private static final String CONTRASENA = "Prueba1!abc😀";
    private static final String FALTA_CONTRASENA = "Se requiere la contraseña del administrador semilla";
    private static final String COMPOSICION =
            "La contraseña debe incluir una mayúscula, una minúscula, un número y un carácter especial";
    private static final Pattern HASH_BCRYPT = Pattern.compile("\\$2[aby]\\$[0-9]{2}\\$");

    private final String base = "semilla_" + UUID.randomUUID().toString().replace("-", "");
    private JdbcTemplate servidor;
    private DriverManagerDataSource datos;
    private JdbcTemplate jdbc;
    private boolean listo;

    @BeforeEach
    void crearBaseAislada() {
        // Cada escenario parte sin migraciones ni usuarios. Solo sus reinicios comparten la base.
        servidor = new JdbcTemplate(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        servidor.execute("CREATE DATABASE " + base);
        String url = "jdbc:postgresql://%s:%d/%s".formatted(POSTGRES.getHost(), POSTGRES.getFirstMappedPort(), base);
        datos = new DriverManagerDataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbc = new JdbcTemplate(datos);
    }

    @AfterEach
    void eliminarBaseAislada() {
        if (servidor != null) {
            servidor.execute("DROP DATABASE IF EXISTS " + base);
        }
    }

    @Test
    void primerArranqueMigraYCreaUnAdministradorActivoConHashVerificable(CapturedOutput salida) {
        arrancar(credenciales(NOMBRE, CORREO_CON_MAYUSCULAS, CONTRASENA));

        comprobarMigraciones();
        var usuario = administradorUnico();
        assertThat(usuario.get("nombre_completo")).isEqualTo(NOMBRE);
        assertThat(usuario.get("correo")).isEqualTo(CORREO);
        assertThat(usuario.get("activo")).isEqualTo(true);
        assertThat(usuario.get("activado_en")).isNotNull();
        String hash = (String) usuario.get("contrasena_hash");
        assertFalse(CONTRASENA.equals(hash));
        var verificador = new BCryptPasswordEncoder();
        assertTrue(verificador.matches(CONTRASENA, hash));
        assertFalse(verificador.matches("OtraClaveFicticia1!", hash));
        comprobarSalidaSegura(salida.getAll(), CORREO, CONTRASENA);
        comprobarSalidaSegura(salida.getAll(), CORREO_CON_MAYUSCULAS, CONTRASENA);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("reinicios")
    void reiniciarConservaTodosLosDatos(String escenario, Map<String, Object> variables, CapturedOutput salida) {
        arrancar(credenciales(NOMBRE, CORREO, CONTRASENA));
        var original = administradorUnico();

        arrancar(variables);

        comprobarSalidaSegura(salida.getAll(), CORREO, CONTRASENA);
        comprobarSalidaSegura(salida.getAll(),
                (String) variables.get("SIMAP_ADMIN_EMAIL"), (String) variables.get("SIMAP_ADMIN_PASSWORD"));
        // Comparar la fila completa detecta incluso un nuevo hash de la misma contraseña con otra sal.
        assertTrue(original.equals(administradorUnico()), "El reinicio alteró la fila del administrador");
    }

    static Stream<Arguments> reinicios() {
        return Stream.of(
                Arguments.of("Mismas credenciales", credenciales(NOMBRE, CORREO, CONTRASENA)),
                Arguments.of("Credenciales diferentes", credenciales("Otro nombre", "otro@example.invalid", "OtraClave1!abc")),
                Arguments.of("Sin variables", Map.of()),
                Arguments.of("Credenciales inválidas", credenciales(" ", "correo-invalido", "corta")));
    }

    @Test
    void respetaAlAdministradorInactivo(CapturedOutput salida) {
        arrancar(credenciales(NOMBRE, CORREO, CONTRASENA));
        assertThat(jdbc.update("UPDATE usuario SET activo = FALSE, correo = ? WHERE correo = ?",
                CORREO_CON_MAYUSCULAS, CORREO)).isOne();
        var original = administradorUnico();

        String otroCorreo = "otro@example.invalid";
        String otraContrasena = "OtraClave1!abc";
        arrancar(credenciales("Otro nombre", otroCorreo, otraContrasena));

        comprobarSalidaSegura(salida.getAll(), CORREO, CONTRASENA);
        comprobarSalidaSegura(salida.getAll(), CORREO_CON_MAYUSCULAS, CONTRASENA);
        comprobarSalidaSegura(salida.getAll(), otroCorreo, otraContrasena);
        assertTrue(original.equals(administradorUnico()), "Se modificó al administrador inactivo");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("entradasInvalidas")
    void rechazaCredencialesInvalidasAntesDeEstarListo(String escenario, Map<String, Object> variables,
                                                       String mensaje, CapturedOutput salida) {
        comprobarFallo(variables, IllegalArgumentException.class, mensaje, salida);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM usuario", Long.class)).isZero();
    }

    static Stream<Arguments> entradasInvalidas() {
        return Stream.of(
                contrasenaInvalida("Ausente", null, FALTA_CONTRASENA),
                contrasenaInvalida("Vacía", "", FALTA_CONTRASENA),
                contrasenaInvalida("Solo espacios", "            ", FALTA_CONTRASENA),
                contrasenaInvalida("Placeholder completo", "${CONTRASENA_PENDIENTE}", FALTA_CONTRASENA),
                contrasenaInvalida("Once caracteres Unicode", "Prueba1!ab😀",
                        "La contraseña debe tener al menos 12 caracteres"),
                contrasenaInvalida("Sin mayúscula", "pruebaficticia1!", COMPOSICION),
                contrasenaInvalida("Sin minúscula", "PRUEBAFICTICIA1!", COMPOSICION),
                contrasenaInvalida("Sin dígito", "PruebaFicticia!", COMPOSICION),
                contrasenaInvalida("Sin carácter especial", "PruebaFicticia1", COMPOSICION),
                contrasenaInvalida("73 bytes UTF-8", "Aa1!" + "é".repeat(34) + "x",
                        "La contraseña no puede superar 72 bytes en UTF-8"),
                Arguments.of("Nombre ausente", credenciales(null, CORREO, CONTRASENA),
                        "Se requiere el nombre completo del administrador semilla"),
                Arguments.of("Nombre en blanco", credenciales("  ", CORREO, CONTRASENA),
                        "Se requiere el nombre completo del administrador semilla"),
                Arguments.of("Correo ausente", credenciales(NOMBRE, null, CONTRASENA),
                        "Se requiere el correo del administrador semilla"),
                Arguments.of("Correo inválido", credenciales(NOMBRE, "SIN-ARROBA", CONTRASENA),
                        "El correo del administrador semilla tiene un formato inválido"));
    }

    private static Arguments contrasenaInvalida(String escenario, String contrasena, String mensaje) {
        return Arguments.of(escenario, credenciales(NOMBRE, CORREO, contrasena), mensaje);
    }

    @Test
    void elConflictoDeCorreoImpideElArranqueYConservaAlOperador(CapturedOutput salida) {
        Flyway.configure().dataSource(datos).load().migrate();
        jdbc.update("""
                INSERT INTO usuario (rol_id, nombre_completo, correo)
                SELECT id, 'Operador existente', ? FROM rol WHERE nombre = 'OPERADOR'
                """, CORREO);
        var original = jdbc.queryForMap("SELECT * FROM usuario");

        comprobarFallo(credenciales(NOMBRE, CORREO_CON_MAYUSCULAS, CONTRASENA), IllegalStateException.class,
                "No se pudo crear el administrador semilla: SIMAP_ADMIN_EMAIL ya pertenece a otro usuario", salida);
        comprobarSalidaSegura(salida.getAll(), CORREO, CONTRASENA);

        assertTrue(original.equals(jdbc.queryForMap("SELECT * FROM usuario")), "Se modificó al operador");
    }

    private void arrancar(Map<String, Object> variables) {
        // El runner lee systemEnvironment directamente. La sustitución local excluye las variables del equipo.
        var entorno = new StandardEnvironment();
        entorno.getPropertySources().replace(SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                new MapPropertySource(SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, variables));
        entorno.getPropertySources().addFirst(new MapPropertySource("postgresPrueba", Map.of(
                "spring.datasource.url", datos.getUrl(),
                "spring.datasource.username", POSTGRES.getUsername(),
                "spring.datasource.password", POSTGRES.getPassword(),
                "SIMAP_JWT_SECRET", SECRETO_JWT_PRUEBA,
                "simap.mqtt.habilitado", false)));

        // Un contexto nuevo ejecuta el ciclo completo de Spring, incluido el ApplicationRunner.
        var aplicacion = new SpringApplication(SimapCoreApplication.class);
        aplicacion.setWebApplicationType(WebApplicationType.NONE);
        aplicacion.setEnvironment(entorno);
        listo = false;
        aplicacion.addListeners(evento -> {
            if (evento instanceof ApplicationReadyEvent) {
                listo = true;
            }
        });
        try (var contexto = aplicacion.run()) {
            assertTrue(listo);
            assertThat(contexto.getBean(ApplicationAvailability.class).getReadinessState())
                    .isEqualTo(ReadinessState.ACCEPTING_TRAFFIC);
        }
    }

    private void comprobarFallo(Map<String, Object> variables, Class<? extends RuntimeException> tipo,
                                String mensaje, CapturedOutput salida) {
        var error = assertThrows(RuntimeException.class, () -> arrancar(variables));
        assertFalse(listo);
        var traza = new StringWriter();
        error.printStackTrace(new PrintWriter(traza));
        comprobarSalidaSegura(traza + salida.getAll(),
                (String) variables.get("SIMAP_ADMIN_EMAIL"), (String) variables.get("SIMAP_ADMIN_PASSWORD"));
        var causa = NestedExceptionUtils.getMostSpecificCause(error);
        assertThat(causa).isExactlyInstanceOf(tipo).hasMessage(mensaje);
        assertTrue(traza.toString().contains(InicializadorAdministradorSemilla.class.getName()));

        // Flyway confirma antes del runner. Consultamos la base tras el fallo para detectar escrituras parciales.
        comprobarMigraciones();
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM usuario u JOIN rol r ON r.id = u.rol_id WHERE r.nombre = 'ADMINISTRADOR'
                """, Long.class)).isZero();
    }

    private void comprobarSalidaSegura(String texto, String correo, String contrasena) {
        if (contrasena != null && !contrasena.isBlank()) {
            assertFalse(texto.contains(contrasena), "Se expuso la contraseña en la salida del arranque");
        }
        if (correo != null && !correo.isBlank()) {
            assertFalse(texto.contains(correo), "Se expuso el correo en la salida del arranque");
        }
        assertFalse(HASH_BCRYPT.matcher(texto).find(), "Se expuso un hash BCrypt");
        assertFalse(texto.contains("INSERT INTO usuario") || texto.contains("PSQLException"),
                "Se expusieron detalles de persistencia");
    }

    private void comprobarMigraciones() {
        assertThat(jdbc.queryForList("SELECT version FROM flyway_schema_history WHERE success", String.class))
                .contains("1", "2");
    }

    private Map<String, Object> administradorUnico() {
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM usuario", Long.class)).isOne();
        return jdbc.queryForMap("""
                SELECT u.* FROM usuario u JOIN rol r ON r.id = u.rol_id WHERE r.nombre = 'ADMINISTRADOR'
                """);
    }

    private static Map<String, Object> credenciales(String nombre, String correo, String contrasena) {
        Map<String, Object> variables = new HashMap<>();
        if (nombre != null) {
            variables.put("SIMAP_ADMIN_NAME", nombre);
        }
        if (correo != null) {
            variables.put("SIMAP_ADMIN_EMAIL", correo);
        }
        if (contrasena != null) {
            variables.put("SIMAP_ADMIN_PASSWORD", contrasena);
        }
        return variables;
    }
}

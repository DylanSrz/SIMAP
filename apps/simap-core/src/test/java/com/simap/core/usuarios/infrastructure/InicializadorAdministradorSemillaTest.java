package com.simap.core.usuarios.infrastructure;

import com.simap.core.usuarios.application.CrearAdministradorSemilla;
import com.simap.core.usuarios.application.GeneradorHashContrasena;
import com.simap.core.usuarios.application.RepositorioAdministradorSemilla;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationInitializer;
import org.springframework.boot.sql.init.dependency.DatabaseInitializationDependencyConfigurer;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.MapPropertySource;
import org.springframework.mock.env.MockEnvironment;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.core.env.StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME;

class InicializadorAdministradorSemillaTest {

    private final CrearAdministradorSemilla crearAdministrador = mock(CrearAdministradorSemilla.class);
    private final MockEnvironment entorno = new MockEnvironment();
    private final InicializadorAdministradorSemilla inicializador =
            new InicializadorAdministradorSemilla(crearAdministrador, entorno);

    @Test
    void transmiteLasVariablesYConservaLaContrasenaLiteral() {
        String contrasena = "  PruebaÚnica1!😀  ";
        definirVariables(Map.of(
                "SIMAP_ADMIN_NAME", "Administrador de prueba",
                "SIMAP_ADMIN_EMAIL", "admin@example.invalid",
                "SIMAP_ADMIN_PASSWORD", contrasena));

        inicializador.run(new DefaultApplicationArguments());

        verify(crearAdministrador).crear("Administrador de prueba", "admin@example.invalid", contrasena);
    }

    @Test
    void delegaCuandoFaltanLasVariablesSinUsarValoresDeOtrasFuentes() {
        definirVariables(Map.of());
        entorno.setProperty("SIMAP_ADMIN_PASSWORD", "OtraFuenteDePrueba1!");

        inicializador.run(new DefaultApplicationArguments());

        verify(crearAdministrador).crear(null, null, null);
    }

    @Test
    void consideraAusenteUnPlaceholderCompletoAunqueExistaLaVariableReferenciada() {
        definirVariables(Map.of(
                "SIMAP_ADMIN_NAME", "Administrador de prueba",
                "SIMAP_ADMIN_PASSWORD", "${CONTRASENA_PENDIENTE}",
                "CONTRASENA_PENDIENTE", "SustitucionDePrueba1!"));

        inicializador.run(new DefaultApplicationArguments());

        verify(crearAdministrador).crear("Administrador de prueba", null, null);
    }

    @ParameterizedTest(name = "[{index}]")
    @ValueSource(strings = {"ClaveFicticia1!-${abc}-Fin", "${abc}ClaveFicticia1!", "ClaveFicticia1!-${CONTRASENA_PENDIENTE}"})
    void conservaLosPlaceholdersIncrustadosSinInterpolarLaContrasena(String contrasena) {
        definirVariables(Map.of("SIMAP_ADMIN_PASSWORD", contrasena, "abc", "ValorFicticio"));

        inicializador.run(new DefaultApplicationArguments());

        verify(crearAdministrador).crear(null, null, contrasena);
    }

    @Test
    void delegaCredencialesNulasSiFaltaLaFuenteDelEntorno() {
        inicializador.run(new DefaultApplicationArguments());

        verify(crearAdministrador).crear(null, null, null);
    }

    @Test
    void propagaElErrorDelCasoDeUsoParaInterrumpirElArranque() {
        var fallo = new IllegalStateException("No se pudo generar el hash de la contraseña");
        doThrow(fallo).when(crearAdministrador).crear(null, null, null);

        assertThatThrownBy(() -> inicializador.run(new DefaultApplicationArguments())).isSameAs(fallo);
    }

    @Test
    void springRegistraElCasoDeUsoYLaDependenciaDelInicializadorRespectoAFlyway() {
        var flyway = mock(Flyway.class);
        new ApplicationContextRunner()
                .withUserConfiguration(AdministradorSemillaConfiguracion.class, DeteccionDeInicializadores.class)
                .withBean(RepositorioAdministradorSemilla.class, () -> mock(RepositorioAdministradorSemilla.class))
                .withBean(GeneradorHashContrasena.class, () -> mock(GeneradorHashContrasena.class))
                .withBean("flywayInitializer", FlywayMigrationInitializer.class, () -> new FlywayMigrationInitializer(flyway))
                .run(contexto -> {
                    assertThat(contexto).hasSingleBean(CrearAdministradorSemilla.class)
                            .hasSingleBean(InicializadorAdministradorSemilla.class);
                    assertThat(contexto.getBeanFactory().getDependenciesForBean("inicializadorAdministradorSemilla"))
                            .contains("flywayInitializer");
                    verify(flyway).migrate();
                });
    }

    private void definirVariables(Map<String, Object> variables) {
        entorno.getPropertySources().addLast(new MapPropertySource(SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, variables));
    }

    @TestConfiguration(proxyBeanMethods = false)
    @Import(DatabaseInitializationDependencyConfigurer.class)
    static class DeteccionDeInicializadores {
    }
}

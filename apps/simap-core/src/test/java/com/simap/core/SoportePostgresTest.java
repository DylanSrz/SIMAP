package com.simap.core;

import com.simap.core.usuarios.application.EmisorTokenAcceso;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.CompositePropertySource;
import org.springframework.core.env.MapPropertySource;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.Set;

import static org.springframework.core.env.StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME;

@ContextConfiguration(initializers = SoportePostgresTest.CredencialesSemillaPrueba.class)
public abstract class SoportePostgresTest {

    private static final String SECRETO_JWT_PRUEBA =
            Base64.getEncoder().encodeToString(new SecureRandom().generateSeed(32));

    @Autowired
    private EmisorTokenAcceso emisorTokenAcceso;

    protected RequestPostProcessor tokenConPermisos(String... permisos) {
        return solicitud -> {
            var token = emisorTokenAcceso.emitir(1, Set.of(permisos));
            solicitud.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token.valor());
            return solicitud;
        };
    }

    protected static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("simap")
                    .withUsername("simap")
                    .withPassword("simap-test")
                    .waitingFor(Wait.forLogMessage(".*database system is ready to accept connections.*\\s", 2)
                            .withStartupTimeout(Duration.ofMinutes(2)));

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void configurarBaseDeDatos(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("SIMAP_JWT_SECRET", () -> SECRETO_JWT_PRUEBA);
    }

    public static class CredencialesSemillaPrueba implements ApplicationContextInitializer<ConfigurableApplicationContext> {

        @Override
        public void initialize(ConfigurableApplicationContext contexto) {
            // Cualquier contexto puede ser el primero en arrancar con la base compartida vacía.
            var fuentes = contexto.getEnvironment().getPropertySources();
            var entorno = new CompositePropertySource(SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
            entorno.addPropertySource(new MapPropertySource("credencialesSemillaPrueba", Map.of(
                    "SIMAP_ADMIN_NAME", "Administrador de prueba",
                    "SIMAP_ADMIN_EMAIL", "admin-semilla@example.invalid",
                    "SIMAP_ADMIN_PASSWORD", "ClaveFicticiaDePrueba1!")));
            entorno.addPropertySource(fuentes.get(SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME));
            fuentes.replace(SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, entorno);
        }
    }
}

package com.simap.core;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

public abstract class SoportePostgresTest {

    protected static final String ADMIN_NOMBRE_PRUEBA = "Administrador SIMAP";
    protected static final String ADMIN_CORREO_PRUEBA = "admin@simap.local";
    protected static final String ADMIN_PASSWORD_PRUEBA = "Clave'Segura#2026!";

    protected static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("simap")
                    .withUsername("simap")
                    .withPassword("simap-test");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void configurarBaseDeDatos(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.flyway.placeholders.admin_nombre", () -> ADMIN_NOMBRE_PRUEBA);
        registry.add("spring.flyway.placeholders.admin_correo", () -> ADMIN_CORREO_PRUEBA);
        registry.add("spring.flyway.placeholders.admin_password", () -> ADMIN_PASSWORD_PRUEBA);
    }
}

package com.simap.core.usuarios.infrastructure;

import com.simap.core.usuarios.application.CrearAdministradorSemilla;
import com.simap.core.usuarios.application.CrearAdministradorSemillaServicio;
import com.simap.core.usuarios.application.GeneradorHashContrasena;
import com.simap.core.usuarios.application.RepositorioAdministradorSemilla;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.ConfigurableEnvironment;

@Configuration(proxyBeanMethods = false)
class AdministradorSemillaConfiguracion {

    @Bean
    CrearAdministradorSemilla crearAdministradorSemilla(
            RepositorioAdministradorSemilla repositorio, GeneradorHashContrasena generadorHash) {
        return new CrearAdministradorSemillaServicio(repositorio, generadorHash);
    }

    @Bean
    @DependsOnDatabaseInitialization
    InicializadorAdministradorSemilla inicializadorAdministradorSemilla(
            CrearAdministradorSemilla crearAdministradorSemilla, ConfigurableEnvironment entorno) {
        // El caso de uso necesita las tablas de V1 y el rol sembrado por V2.
        return new InicializadorAdministradorSemilla(crearAdministradorSemilla, entorno);
    }
}

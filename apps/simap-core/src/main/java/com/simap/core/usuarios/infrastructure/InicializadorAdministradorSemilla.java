package com.simap.core.usuarios.infrastructure;

import com.simap.core.usuarios.application.CrearAdministradorSemilla;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.PropertySource;

import java.util.regex.Pattern;

import static org.springframework.core.env.StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME;

class InicializadorAdministradorSemilla implements ApplicationRunner {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{[^{}]*}");

    private final CrearAdministradorSemilla crearAdministradorSemilla;
    private final ConfigurableEnvironment entorno;

    InicializadorAdministradorSemilla(CrearAdministradorSemilla crearAdministradorSemilla, ConfigurableEnvironment entorno) {
        this.crearAdministradorSemilla = crearAdministradorSemilla;
        this.entorno = entorno;
    }

    @Override
    public void run(ApplicationArguments argumentos) {
        // La fuente de entorno da acceso al valor literal, sin resolución de placeholders.
        var variables = entorno.getPropertySources().get(SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        String contrasena = leerVariable(variables, "SIMAP_ADMIN_PASSWORD");
        // Por precaución, un placeholder completo cuenta como ausente porque podría ser literal o estar sin resolver.
        if (contrasena != null && PLACEHOLDER.matcher(contrasena).matches()) {
            contrasena = null;
        }

        // El caso de uso decide si necesita credenciales. Sus errores deben impedir completar el arranque.
        crearAdministradorSemilla.crear(
                leerVariable(variables, "SIMAP_ADMIN_NAME"),
                leerVariable(variables, "SIMAP_ADMIN_EMAIL"),
                contrasena);
    }

    private static String leerVariable(PropertySource<?> variables, String nombre) {
        return variables != null && variables.getProperty(nombre) instanceof String valor ? valor : null;
    }
}

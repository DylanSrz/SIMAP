package com.simap.core.usuarios.infrastructure;

import com.simap.core.usuarios.application.AutenticarUsuario;
import com.simap.core.usuarios.application.AutenticarUsuarioServicio;
import com.simap.core.usuarios.application.EmisorTokenAcceso;
import com.simap.core.usuarios.application.RepositorioIdentidadesAutenticacion;
import com.simap.core.usuarios.application.VerificadorContrasena;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class AutenticacionConfiguracion {

    @Bean
    AutenticarUsuario autenticarUsuario(RepositorioIdentidadesAutenticacion repositorio,
            VerificadorContrasena verificador, EmisorTokenAcceso emisor) {
        return new AutenticarUsuarioServicio(repositorio, verificador, emisor);
    }
}

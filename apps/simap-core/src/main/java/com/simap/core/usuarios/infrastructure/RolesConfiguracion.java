package com.simap.core.usuarios.infrastructure;

import com.simap.core.usuarios.application.CatalogoPermisos;
import com.simap.core.usuarios.application.ConsultarUsuariosDeRoles;
import com.simap.core.usuarios.application.EjecutarEscrituraRoles;
import com.simap.core.usuarios.application.GestionarRoles;
import com.simap.core.usuarios.application.GestionarRolesServicio;
import com.simap.core.usuarios.application.RepositorioRoles;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class RolesConfiguracion {

    @Bean
    GestionarRoles gestionarRoles(RepositorioRoles roles, CatalogoPermisos permisos,
            ConsultarUsuariosDeRoles usuarios, EjecutarEscrituraRoles escritura) {
        return new GestionarRolesServicio(roles, permisos, usuarios, escritura);
    }
}

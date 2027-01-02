package com.simap.core.areas.infrastructure;

import com.simap.core.areas.application.ConsultarMotoresActivosDeArea;
import com.simap.core.areas.application.GestionarAreas;
import com.simap.core.areas.application.GestionarAreasServicio;
import com.simap.core.areas.application.RepositorioAreas;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration(proxyBeanMethods = false)
class AreasConfiguracion {

    @Bean
    GestionarAreas gestionarAreas(RepositorioAreas areas, ConsultarMotoresActivosDeArea motores,
            JdbcTemplate jdbc, PlatformTransactionManager gestor) {
        return new GestionarAreasTransaccional(new GestionarAreasServicio(areas, motores), jdbc, gestor);
    }
}

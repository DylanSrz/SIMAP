package com.simap.core.referencia.infrastructure;

import com.simap.core.referencia.application.ConsultarRequisitoManual;
import com.simap.core.referencia.application.ConsultarRequisitoManualServicio;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration(proxyBeanMethods = false)
@Profile("dev & !prod")
class ReferenciaConfiguracion {

    @Bean
    ConsultarRequisitoManual consultarRequisitoManual() {
        return new ConsultarRequisitoManualServicio(new MaquinasEnMemoria());
    }
}

package com.simap.core;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("prod")
class PerfilProdTest extends SoportePostgresTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ApplicationContext contexto;

    @Test
    void laInfraestructuraJwtNoActivaFiltrosNiUsuariosHttpPorDefecto() {
        assertThat(contexto.containsBean("springSecurityFilterChain")).isFalse();
        assertThat(contexto.getBeansOfType(UserDetailsService.class)).isEmpty();
    }

    @Test
    void exponeSaludSinDetallesInternos() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());
        mvc.perform(get("/actuator/env")).andExpect(status().isNotFound());
    }

    @Test
    void mantieneDisponiblesLosEndpointsDeLecturasDeMotorEnProduccion() throws Exception {
        mvc.perform(get("/api/v1/maquinas/{codigo}/lecturas", " "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").exists());
        mvc.perform(get("/api/v1/maquinas/{codigo}/lecturas/actual", " "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").exists());
        mvc.perform(get("/api/v1/maquinas/{codigo}/lecturas/stream", " "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").exists());
    }

    @Test
    void noPublicaEjemplosNiDocumentacion() throws Exception {
        mvc.perform(get("/api/v1/referencia/maquinas/MOT-01/requisito-manual"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/lecturas/recientes"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/swagger-ui")).andExpect(status().isNotFound());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isNotFound());
        mvc.perform(get("/webjars/swagger-ui/index.html")).andExpect(status().isNotFound());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isNotFound());
        mvc.perform(get("/v3/api-docs.yaml")).andExpect(status().isNotFound());
    }
}

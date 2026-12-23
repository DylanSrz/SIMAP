package com.simap.core;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.profiles.active=")
@AutoConfigureMockMvc
class PerfilPredeterminadoTest extends SoportePostgresTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private Environment entorno;

    @Test
    void iniciaConSaludYConLasRutasDeDesarrolloDesactivadas() throws Exception {
        assertThat(entorno.getActiveProfiles()).isEmpty();
        assertThat(entorno.getDefaultProfiles()).containsExactly("prod");
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());
        mvc.perform(get("/swagger-ui")).andExpect(status().isNotFound());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/referencia/maquinas/MOT-01/requisito-manual"))
                .andExpect(status().isNotFound());
    }
}

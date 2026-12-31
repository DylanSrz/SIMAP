package com.simap.core;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "prod"})
class PerfilMixtoTest extends SoportePostgresTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void prodMantieneDeshabilitadasLasRutasDeDesarrolloAunqueDevEsteActivo() throws Exception {
        mvc.perform(get("/swagger-ui")).andExpect(status().isNotFound());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/lecturas/recientes").with(tokenConPermisos("MAQUINA_VER")))
                .andExpect(status().isNotFound());
    }
}

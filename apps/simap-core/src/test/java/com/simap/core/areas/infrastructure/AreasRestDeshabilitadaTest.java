package com.simap.core.areas.infrastructure;

import com.simap.core.SoportePostgresTest;
import com.simap.core.areas.application.GestionarAreas;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AreasRestDeshabilitadaTest extends SoportePostgresTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ApplicationContext contexto;

    @Test
    void elArranqueNormalConservaElCasoDeUsoPeroNoPublicaLasRutas() throws Exception {
        assertThat(contexto.getBeansOfType(GestionarAreas.class)).hasSize(1);
        assertThat(contexto.getBeansOfType(AreasController.class)).isEmpty();

        mvc.perform(get("/api/v1/areas")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/areas/42")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/areas").contentType(MediaType.APPLICATION_JSON).content("""
                        {"codigo":"BOD-01","nombre":"Bodega"}
                        """)).andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/v1/areas/42").contentType(MediaType.APPLICATION_JSON).content("""
                        {"nombre":"Bodega"}
                        """)).andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/v1/areas/42/desactivar")).andExpect(status().isUnauthorized());

        mvc.perform(get("/api/v1/areas")
                .with(tokenConPermisos("AREA_GESTIONAR")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/areas/42")
                .with(tokenConPermisos("AREA_GESTIONAR")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/areas")
                .with(tokenConPermisos("AREA_GESTIONAR"))
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"codigo":"BOD-01","nombre":"Bodega"}
                        """)).andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/areas/42")
                .with(tokenConPermisos("AREA_GESTIONAR"))
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"nombre":"Bodega"}
                        """)).andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/areas/42/desactivar")
                .with(tokenConPermisos("AREA_GESTIONAR")))
                .andExpect(status().isForbidden());
    }
}

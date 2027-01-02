package com.simap.core;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class PerfilDevTest extends SoportePostgresTest {

    private static final String CONSULTA = "/api/v1/referencia/maquinas/{codigo}/requisito-manual";

    @Autowired
    private MockMvc mvc;

    @Test
    void saludDisponible() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void documentaLaConsultaEnSwagger() throws Exception {
        mvc.perform(get("/swagger-ui"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/swagger-ui/index.html"));
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs/swagger-config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value("/v3/api-docs"));
        String respuestas = "$.paths['" + CONSULTA + "'].get.responses";
        mvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.paths['/api/auth/login'].post.responses['200']").exists())
                .andExpect(jsonPath("$.paths['/api/auth/login'].post.responses['413']").exists())
                .andExpect(jsonPath("$.paths['/api/auth/login'].post.responses['415']").exists())
                .andExpect(jsonPath("$.paths['/api/auth/login'].post.security").isEmpty())
                .andExpect(jsonPath("$.paths['/api/v1/roles'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/roles/{id}'].put.responses['409']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/permisos'].get.responses['403']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/areas'].get.responses['200']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/areas/{id}'].patch.responses['403']").exists())
                .andExpect(status().isOk())
                .andExpect(jsonPath(respuestas + "['200'].content['application/json'].schema").exists())
                .andExpect(jsonPath(respuestas + "['404']").exists())
                .andExpect(jsonPath(respuestas + "['404'].content").doesNotExist());
    }

    @Test
    void consultaElRequisitoSinActivarLaMaquina() throws Exception {
        mvc.perform(get(CONSULTA, "MOT-01").with(tokenConPermisos("MAQUINA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").value("MOT-01"))
                .andExpect(jsonPath("$.cumple").value(true));
        mvc.perform(get(CONSULTA, "MOT-02").with(tokenConPermisos("MAQUINA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cumple").value(false));
    }

    @Test
    void responde404SiNoExisteLaMaquina() throws Exception {
        mvc.perform(get(CONSULTA, "DESCONOCIDA").with(tokenConPermisos("MAQUINA_VER")))
                .andExpect(status().isNotFound())
                .andExpect(content().string(""));
    }
}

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
class PerfilDevTest {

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
        mvc.perform(get("/swagger-ui/swagger-ui-bundle.js")).andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs/swagger-config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value("/v3/api-docs"));
        String respuestas = "$.paths['" + CONSULTA + "'].get.responses";
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(respuestas + "['200'].content['application/json'].schema").exists())
                .andExpect(jsonPath(respuestas + "['404']").exists())
                .andExpect(jsonPath(respuestas + "['404'].content").doesNotExist());
    }

    @Test
    void consultaElRequisitoSinActivarLaMaquina() throws Exception {
        mvc.perform(get(CONSULTA, "MOT-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").value("MOT-01"))
                .andExpect(jsonPath("$.cumple").value(true));
        mvc.perform(get(CONSULTA, "MOT-02"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cumple").value(false));
    }

    @Test
    void responde404SiNoExisteLaMaquina() throws Exception {
        mvc.perform(get(CONSULTA, "DESCONOCIDA"))
                .andExpect(status().isNotFound())
                .andExpect(content().string(""));
    }
}

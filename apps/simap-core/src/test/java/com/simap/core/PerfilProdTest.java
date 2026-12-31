package com.simap.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
    void soloUsaBearerSinCrearUsuariosPorDefectoNiSesion() throws Exception {
        assertThat(contexto.getBeansOfType(UserDetailsService.class)).isEmpty();
        mvc.perform(get("/api/v1/maquinas/MOT-01/lecturas")
                        .header(HttpHeaders.AUTHORIZATION, "Basic dXN1YXJpbzpwcnVlYmE="))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                .andExpect(resultado -> assertNull(resultado.getRequest().getSession(false)));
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
        mvc.perform(get("/api/v1/maquinas/{codigo}/lecturas", " ").with(tokenConPermisos("MAQUINA_VER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").exists());
        mvc.perform(get("/api/v1/maquinas/{codigo}/lecturas/actual", " ").with(tokenConPermisos("MAQUINA_VER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").exists());
        mvc.perform(get("/api/v1/maquinas/{codigo}/lecturas/stream", " ").with(tokenConPermisos("MAQUINA_VER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").exists());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void noPublicaEjemplosNiDocumentacionAunqueSePresenteUnBearer(boolean conBearer) throws Exception {
        for (String ruta : List.of("/api/v1/referencia/maquinas/MOT-01/requisito-manual",
                "/api/v1/lecturas/recientes", "/swagger-ui", "/swagger-ui/index.html",
                "/webjars/swagger-ui/index.html", "/v3/api-docs", "/v3/api-docs.yaml")) {
            var solicitud = get(ruta);
            if (conBearer) {
                solicitud.with(tokenConPermisos("MAQUINA_VER"));
            }
            mvc.perform(solicitud).andExpect(status().isNotFound());
        }
    }
}

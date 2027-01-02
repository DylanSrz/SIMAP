package com.simap.core.areas.infrastructure;

import com.simap.core.SoportePostgresTest;
import com.simap.core.areas.application.GestionarAreas;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional(isolation = Isolation.READ_COMMITTED)
class AreasRestIntegracionTest extends SoportePostgresTest {

    private static final String RUTA = "/api/v1/areas";
    private static final String PERMISO = "AREA_GESTIONAR";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private GestionarAreas areas;

    @Test
    void exigeElPermisoEnLasCincoOperaciones() throws Exception {
        for (MockHttpServletRequestBuilder solicitud : solicitudes(42)) {
            mvc.perform(solicitud).andExpect(status().isUnauthorized());
        }
        for (MockHttpServletRequestBuilder solicitud : solicitudes(42)) {
            mvc.perform(solicitud.with(tokenConPermisos("ROL_GESTIONAR", "ROLE_" + PERMISO)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.mensaje").value("Permisos insuficientes"));
        }
    }

    @Test
    void publicaLasCincoOperacionesParaQuienTieneElPermiso() throws Exception {
        mvc.perform(crearArea().with(tokenConPermisos(PERMISO))).andExpect(status().isCreated());
        var area = areas.listar().stream().filter(elemento -> elemento.codigo().equals("BOD-HTTP"))
                .findFirst().orElseThrow();
        String detalle = RUTA + "/" + area.id();

        mvc.perform(get(RUTA).with(tokenConPermisos(PERMISO))).andExpect(status().isOk());
        mvc.perform(get(detalle).with(tokenConPermisos(PERMISO)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Bodega HTTP"));
        mvc.perform(renombrar(detalle).with(tokenConPermisos(PERMISO)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Patio HTTP"));
        mvc.perform(patch(detalle + "/desactivar").with(tokenConPermisos(PERMISO)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.activo").value(false));
    }

    private static List<MockHttpServletRequestBuilder> solicitudes(long id) {
        String detalle = RUTA + "/" + id;
        return List.of(get(RUTA), get(detalle), crearArea(), renombrar(detalle), patch(detalle + "/desactivar"));
    }

    private static MockHttpServletRequestBuilder crearArea() {
        return post(RUTA).contentType(MediaType.APPLICATION_JSON)
                .content("{\"codigo\":\"BOD-HTTP\",\"nombre\":\"Bodega HTTP\"}");
    }

    private static MockHttpServletRequestBuilder renombrar(String detalle) {
        return patch(detalle).contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"Patio HTTP\"}");
    }
}

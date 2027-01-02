package com.simap.core.usuarios.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.simap.core.SoportePostgresTest;
import com.simap.core.usuarios.application.GestionarRoles;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.SQLException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
@Transactional(isolation = Isolation.READ_COMMITTED)
class RolesRestIntegracionTest extends SoportePostgresTest {

    private static final String ROLES = "/api/v1/roles";
    private static final String CATALOGO = "/api/v1/permisos";
    private static final String GESTIONAR = "ROL_GESTIONAR";
    private static final String ALTA = """
            {"nombre":" Jefe  de turno ","descripcion":"Planta","permisos":["MAQUINA_VER"]}
            """;
    private static final String EDICION = """
            {"nombre":"Coordinador","descripcion":"Planta","activo":false,"permisos":["AREA_GESTIONAR"]}
            """;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void creaConsultaEditaYEliminaUnRol() throws Exception {
        String detalle = ROLES + "/" + crearRol(ALTA);
        mvc.perform(get(ROLES).with(tokenConPermisos(GESTIONAR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.nombre == 'Jefe de turno')]").isNotEmpty());
        mvc.perform(get(detalle).with(tokenConPermisos(GESTIONAR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Jefe de turno"))
                .andExpect(jsonPath("$.esSistema").value(false))
                .andExpect(jsonPath("$.esPlantilla").value(false))
                .andExpect(jsonPath("$.activo").value(true))
                .andExpect(jsonPath("$.permisos[0]").value("MAQUINA_VER"));
        mvc.perform(json(put(detalle), EDICION).with(tokenConPermisos(GESTIONAR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Coordinador"))
                .andExpect(jsonPath("$.activo").value(false))
                .andExpect(jsonPath("$.permisos[0]").value("AREA_GESTIONAR"));
        mvc.perform(delete(detalle).with(tokenConPermisos(GESTIONAR)))
                .andExpect(status().isNoContent()).andExpect(content().string(""));
        mvc.perform(get(detalle).with(tokenConPermisos(GESTIONAR))).andExpect(status().isNotFound());
        mvc.perform(delete(detalle).with(tokenConPermisos(GESTIONAR))).andExpect(status().isNotFound());
        mvc.perform(json(put(detalle), EDICION).with(tokenConPermisos(GESTIONAR))).andExpect(status().isNotFound());
    }

    @Test
    void exponeLosCatorcePermisosDelCatalogo() throws Exception {
        mvc.perform(get(CATALOGO).with(tokenConPermisos(GESTIONAR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(14)))
                .andExpect(jsonPath("$[?(@.codigo == 'ROL_GESTIONAR')].modulo", hasItem("usuarios")));
    }

    @Test
    void exigeBearerValidoYPermisoExactoEnLasSeisOperaciones() throws Exception {
        for (var solicitud : solicitudes()) {
            mvc.perform(solicitud).andExpect(status().isUnauthorized())
                    .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));
        }
        mvc.perform(get(ROLES).header(HttpHeaders.AUTHORIZATION, "Bearer invalido"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, containsString("invalid_token")));
        for (var solicitud : solicitudes()) {
            mvc.perform(solicitud.with(tokenConPermisos("ADMINISTRADOR", "ROLE_" + GESTIONAR, "AREA_GESTIONAR")))
                    .andExpect(status().isForbidden())
                    .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, containsString("insufficient_scope")))
                    .andExpect(jsonPath("$.mensaje").value("Permisos insuficientes"));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{",
            "[]",
            "{}",
            "{\"nombre\":1,\"descripcion\":\"\",\"permisos\":[\"MAQUINA_VER\"]}",
            "{\"nombre\":\"Jefe\",\"descripcion\":null,\"permisos\":[\"MAQUINA_VER\"]}",
            "{\"nombre\":\"Jefe\",\"descripcion\":\"\",\"permisos\":\"MAQUINA_VER\"}",
            "{\"nombre\":\"Jefe\",\"descripcion\":\"\",\"permisos\":[null]}",
            "{\"nombre\":\"Jefe\",\"descripcion\":\"\",\"permisos\":[]}",
            "{\"nombre\":\"Jefe\",\"descripcion\":\"\",\"permisos\":[\"DESCONOCIDO\"]}",
            "{\"nombre\":\"Jefe\",\"descripcion\":\"\",\"permisos\":[\"MAQUINA_VER\"],\"esSistema\":true}",
            "{\"nombre\":\"Jefe\",\"descripcion\":\"\",\"permisos\":[\"MAQUINA_VER\"],\"activo\":false}"
    })
    void rechazaAltasInvalidas(String cuerpo) throws Exception {
        mvc.perform(json(post(ROLES), cuerpo).with(tokenConPermisos(GESTIONAR)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje").isString());
    }

    @Test
    void validaIdentificadoresYCamposDeEdicion() throws Exception {
        String detalle = ROLES + "/" + crearRol(ALTA);
        for (String cuerpo : List.of(ALTA, EDICION.replace("false", "\"false\""),
                EDICION.replace("\"activo\":false", "\"activo\":false,\"esPlantilla\":true"))) {
            mvc.perform(json(put(detalle), cuerpo).with(tokenConPermisos(GESTIONAR)))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje").isString());
        }
        for (String id : List.of("0", "-4", "abc", "9223372036854775808")) {
            mvc.perform(get(ROLES + "/" + id).with(tokenConPermisos(GESTIONAR)))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje").isString());
        }
    }

    @Test
    void rechazaNombresDuplicadosYRolesConUsuariosAsociados() throws Exception {
        long id = crearRol(ALTA);
        mvc.perform(json(post(ROLES), ALTA.replace(" Jefe  de turno ", "JEFE DE TURNO"))
                        .with(tokenConPermisos(GESTIONAR)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value("Ya existe un rol con ese nombre."));
        asociarUsuario(id, false);
        mvc.perform(json(put(ROLES + "/" + id), EDICION).with(tokenConPermisos(GESTIONAR)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Coordinador"));
        mvc.perform(delete(ROLES + "/" + id).with(tokenConPermisos(GESTIONAR)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.mensaje", containsString("usuarios asociados")));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void rechazaEditarUnaPlantillaConUsuariosActivosOInactivos(boolean activo) throws Exception {
        long id = jdbc.queryForObject("SELECT id FROM rol WHERE nombre = 'OPERADOR'", Long.class);
        asociarUsuario(id, activo);
        String detalle = ROLES + "/" + id;
        String original = mvc.perform(get(detalle).with(tokenConPermisos(GESTIONAR)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        mvc.perform(json(put(detalle), EDICION).with(tokenConPermisos(GESTIONAR)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.mensaje", containsString("usuarios asociados")));
        mvc.perform(delete(detalle).with(tokenConPermisos(GESTIONAR)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.mensaje", containsString("usuarios asociados")));
        mvc.perform(get(detalle).with(tokenConPermisos(GESTIONAR)))
                .andExpect(status().isOk()).andExpect(content().json(original));
    }

    @Test
    void permiteEditarUnaPlantillaSinUsuariosYConservaSuMarca() throws Exception {
        long id = jdbc.queryForObject("SELECT id FROM rol WHERE nombre = 'OPERADOR'", Long.class);
        mvc.perform(json(put(ROLES + "/" + id), EDICION).with(tokenConPermisos(GESTIONAR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.esPlantilla").value(true))
                .andExpect(jsonPath("$.nombre").value("Coordinador"));
    }

    @Test
    void protegeElRolAdministrador() throws Exception {
        Long id = jdbc.queryForObject("SELECT id FROM rol WHERE nombre = 'ADMINISTRADOR'", Long.class);
        String detalle = ROLES + "/" + id;
        mvc.perform(json(put(detalle), EDICION).with(tokenConPermisos(GESTIONAR)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.mensaje", containsString("rol de sistema")));
        mvc.perform(delete(detalle).with(tokenConPermisos(GESTIONAR)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.mensaje", containsString("rol de sistema")));
        mvc.perform(get(detalle).with(tokenConPermisos(GESTIONAR)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.esSistema").value(true));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void rechazaRetirarElPermisoODesactivarElRolDelUltimoGestor(boolean retirarPermiso) throws Exception {
        long id = crearRol(ALTA.replace("MAQUINA_VER", GESTIONAR));
        asociarUsuario(id, true);
        jdbc.update("UPDATE usuario SET activo = false WHERE rol_id <> ?", id);
        String edicion = retirarPermiso ? EDICION.replace("false", "true") : EDICION.replace("AREA_GESTIONAR", GESTIONAR);

        mvc.perform(json(put(ROLES + "/" + id), edicion).with(tokenConPermisos(GESTIONAR)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.mensaje", containsString(GESTIONAR)));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"08006", "08006 detalle no seguro"})
    void sanitizaElErrorInesperadoDePersistencia(String estado, CapturedOutput salida) throws Exception {
        var servicio = mock(GestionarRoles.class);
        when(servicio.listar()).thenThrow(new DataAccessResourceFailureException("sentencia SQL privada",
                new SQLException("detalle privado del controlador", estado)));
        MockMvcBuilders.standaloneSetup(new RolesController(servicio)).build()
                .perform(get(ROLES))
                .andExpect(status().isInternalServerError())
                .andExpect(content().json("{\"mensaje\":\"No se pudo completar la operación de roles.\"}"));
        assertThat(salida.getAll()).contains("Error inesperado al gestionar roles")
                .doesNotContain("sentencia SQL privada", "detalle privado del controlador", "detalle no seguro",
                        "DataAccessResourceFailureException", "SQLException");
        if ("08006".equals(estado)) {
            assertThat(salida.getAll()).contains("(SQLState 08006)");
        } else {
            assertThat(salida.getAll()).doesNotContain("SQLState");
        }
    }

    private long crearRol(String cuerpo) throws Exception {
        var respuesta = mvc.perform(json(post(ROLES), cuerpo).with(tokenConPermisos(GESTIONAR)))
                .andExpect(status().isCreated()).andReturn().getResponse();
        long id = mapper.readTree(respuesta.getContentAsString()).path("id").longValue();
        assertThat(respuesta.getHeader(HttpHeaders.LOCATION)).isEqualTo(ROLES + "/" + id);
        return id;
    }

    private void asociarUsuario(long rolId, boolean activo) {
        jdbc.update("""
                INSERT INTO usuario (rol_id, nombre_completo, correo, activo)
                VALUES (?, 'Usuario de prueba REST', 'rol-rest@example.invalid', ?)
                """, rolId, activo);
    }

    private static List<MockHttpServletRequestBuilder> solicitudes() {
        String detalle = ROLES + "/1";
        return List.of(get(ROLES), get(detalle), json(post(ROLES), ALTA),
                json(put(detalle), EDICION), delete(detalle), get(CATALOGO));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder solicitud, String cuerpo) {
        return solicitud.contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }
}
